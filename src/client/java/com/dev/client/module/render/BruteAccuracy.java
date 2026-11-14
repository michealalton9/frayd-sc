package com.dev.client.module.render;

import com.dev.client.module.ToggleNotifications;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;

final class BruteAccuracy {
	private static final int RADIUS = 2;
	private static final int MIN_CAVE_BLOCKS = 500;
	private static final int SUSPICIOUS_PERCENT = 60;

	private final Map<Long, Sample> samples;
	private final Long2ObjectMap<OreKind> predicted = new Long2ObjectOpenHashMap<>();
	private final int minY;
	private final int maxY;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private int caves;
	private int caveMatches;
	private int exposed;
	private int found;
	private int wrong;

	private BruteAccuracy(Map<Long, Sample> samples, int minY, int maxY) {
		this.samples = samples;
		this.minY = minY;
		this.maxY = maxY;
	}

	static boolean ready(Minecraft mc, SeedWorld world, Map<Long, PredictedOres> predictions) {
		ChunkPos center = mc.player.chunkPosition();
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				int x = center.x + dx;
				int z = center.z + dz;
				if (!predictions.containsKey(ChunkPos.asLong(x, z)) || world.terrainNow(x, z) == null
						|| mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) == null) {
					return false;
				}
			}
		}
		return true;
	}

	static void check(Minecraft mc, SeedWorld world, Map<Long, PredictedOres> predictions, boolean quiet) {
		ChunkPos center = mc.player.chunkPosition();
		Map<Long, Sample> samples = new HashMap<>();
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				int x = center.x + dx;
				int z = center.z + dz;
				long key = ChunkPos.asLong(x, z);
				PredictedOres ores = predictions.get(key);
				SeedChunk generated = world.terrainNow(x, z);
				LevelChunk client = mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
				if (ores != null && generated != null && client != null) {
					samples.put(key, Sample.of(client, generated, ores));
				}
			}
		}
		if (samples.isEmpty()) {
			if (!quiet) {
				ToggleNotifications.info("Xray (Brute): still calculating, try again in a moment.");
			}
			return;
		}
		BruteAccuracy accuracy = new BruteAccuracy(samples, mc.level.getMinY(), mc.level.getMaxY());
		world.background(() -> {
			accuracy.run();
			mc.execute(() -> accuracy.report(quiet));
		});
	}

	private void run() {
		for (Sample sample : this.samples.values()) {
			for (int i = 0; i < sample.ores().positions().length; i++) {
				this.predicted.put(sample.ores().positions()[i], sample.ores().kinds()[i]);
			}
		}
		for (Map.Entry<Long, Sample> entry : this.samples.entrySet()) {
			int baseX = ChunkPos.getX(entry.getKey()) << 4;
			int baseZ = ChunkPos.getZ(entry.getKey()) << 4;
			Sample sample = entry.getValue();
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					int top = Math.min(sample.surface()[z * 16 + x], sample.generated().getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z)) - 4;
					for (int y = this.minY + 1; y < top; y++) {
						checkBlock(baseX + x, y, baseZ + z);
					}
				}
			}
		}
	}

	private void checkBlock(int x, int y, int z) {
		BlockState client = client(x, y, z);
		if (client == null) {
			return;
		}
		if (client.isAir()) {
			if (airNeighbours(x, y, z) >= 3) {
				this.caves++;
				BlockState generated = generated(x, y, z);
				if (generated != null && generated.isAir()) {
					this.caveMatches++;
				}
			}
			return;
		}
		if (!client.getFluidState().isEmpty() || !revealed(x, y, z)) {
			return;
		}
		OreKind actual = OreKind.of(client.getBlock());
		OreKind guess = this.predicted.get(BlockPos.asLong(x, y, z));
		if (actual != null) {
			this.exposed++;
			if (guess == actual) {
				this.found++;
			}
		}
		if (guess != null && guess != actual) {
			this.wrong++;
		}
	}

	private int airNeighbours(int x, int y, int z) {
		int count = 0;
		for (Direction direction : Direction.values()) {
			BlockState state = client(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ());
			if (state != null && state.isAir()) {
				count++;
			}
		}
		return count;
	}

	private boolean revealed(int x, int y, int z) {
		for (Direction direction : Direction.values()) {
			int nx = x + direction.getStepX();
			int ny = y + direction.getStepY();
			int nz = z + direction.getStepZ();
			BlockState client = client(nx, ny, nz);
			if (client != null && client.isAir()) {
				BlockState generated = generated(nx, ny, nz);
				if (generated != null && generated.isAir()) {
					return true;
				}
			}
		}
		return false;
	}

	private BlockState client(int x, int y, int z) {
		Sample sample = this.samples.get(ChunkPos.asLong(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)));
		if (sample == null || y < this.minY || y > this.maxY) {
			return null;
		}
		int index = SectionPos.blockToSectionCoord(y) - SectionPos.blockToSectionCoord(this.minY);
		if (index < 0 || index >= sample.client().length) {
			return null;
		}
		return sample.client()[index].getBlockState(x & 15, y & 15, z & 15);
	}

	private BlockState generated(int x, int y, int z) {
		Sample sample = this.samples.get(ChunkPos.asLong(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)));
		return sample == null ? null : sample.generated().getBlockState(this.pos.set(x, y, z));
	}

	private void report(boolean quiet) {
		if (this.caves < MIN_CAVE_BLOCKS) {
			if (!quiet) {
				ToggleNotifications.info("Xray (Brute): not enough open caves nearby to check the seed. Try again near a cave.");
			}
			return;
		}
		int percent = Math.round(100.0F * this.caveMatches / this.caves);
		StringBuilder text = new StringBuilder("Xray (Brute): caves ").append(percent).append("% match the seed (")
				.append(this.caves).append(" blocks). ");
		if (this.exposed > 0) {
			text.append("Exposed ores: ").append(this.found).append('/').append(this.exposed).append(" predicted");
			if (this.wrong > 0) {
				text.append(", ").append(this.wrong).append(" predicted ores weren't there");
			}
			text.append('.');
		} else {
			text.append("No exposed ores nearby to compare.");
		}
		if (percent < SUSPICIOUS_PERCENT) {
			text.append(" §cThe seed looks wrong, or this area wasn't generated by vanilla 1.18+ with it.");
		}
		ToggleNotifications.info(text.toString());
	}

	private record Sample(LevelChunkSection[] client, int[] surface, SeedChunk generated, PredictedOres ores) {
		static Sample of(LevelChunk chunk, SeedChunk generated, PredictedOres ores) {
			LevelChunkSection[] source = chunk.getSections();
			LevelChunkSection[] sections = new LevelChunkSection[source.length];
			for (int i = 0; i < source.length; i++) {
				sections[i] = source[i].copy();
			}
			int[] surface = new int[256];
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					surface[z * 16 + x] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				}
			}
			return new Sample(sections, surface, generated, ores);
		}
	}
}
