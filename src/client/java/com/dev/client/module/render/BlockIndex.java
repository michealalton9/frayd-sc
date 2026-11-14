package com.dev.client.module.render;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

final class BlockIndex {
	private static final long BUDGET_NANOS = 6_000_000L;

	private final Long2ObjectOpenHashMap<LongOpenHashSet> chunks = new Long2ObjectOpenHashMap<>();
	private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();
	private ClientLevel level;
	private Predicate<BlockState> matches = state -> false;
	private ChunkCounts counts = (block, count) -> {
	};

	void reset() {
		this.chunks.clear();
		this.pending.clear();
		this.level = null;
	}

	void tick(ClientLevel level, Vec3 player, int renderDistance, Predicate<BlockState> matches, boolean filterChanged, ChunkCounts counts) {
		this.matches = matches;
		this.counts = counts;
		if (level != this.level || filterChanged) {
			rebuild(level, player, renderDistance);
		}
		long deadline = System.nanoTime() + BUDGET_NANOS;
		while (!this.pending.isEmpty() && System.nanoTime() < deadline) {
			scanChunk(this.pending.removeFirstLong());
		}
	}

	void onChunkLoad(ClientLevel level, LevelChunk chunk) {
		if (level == this.level) {
			this.pending.add(chunk.getPos().toLong());
		}
	}

	void onChunkUnload(ClientLevel level, LevelChunk chunk) {
		if (level == this.level) {
			long key = chunk.getPos().toLong();
			this.chunks.remove(key);
			this.pending.remove(key);
		}
	}

	void onBlockChanged(ClientLevel level, BlockPos pos, BlockState state) {
		if (level != this.level) {
			return;
		}
		long key = ChunkPos.asLong(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
		if (this.pending.contains(key)) {
			return;
		}
		LongOpenHashSet found = this.chunks.get(key);
		if (this.matches.test(state)) {
			if (found == null) {
				found = new LongOpenHashSet();
				this.chunks.put(key, found);
			}
			found.add(pos.asLong());
		} else if (found != null && found.remove(pos.asLong()) && found.isEmpty()) {
			this.chunks.remove(key);
		}
	}

	void forEach(LongConsumer action) {
		for (LongOpenHashSet found : this.chunks.values()) {
			found.forEach(action);
		}
	}

	private void rebuild(ClientLevel level, Vec3 player, int renderDistance) {
		this.chunks.clear();
		this.pending.clear();
		this.level = level;
		int centerX = SectionPos.blockToSectionCoord(player.x);
		int centerZ = SectionPos.blockToSectionCoord(player.z);
		LongArrayList keys = new LongArrayList();
		for (int x = centerX - renderDistance; x <= centerX + renderDistance; x++) {
			for (int z = centerZ - renderDistance; z <= centerZ + renderDistance; z++) {
				keys.add(ChunkPos.asLong(x, z));
			}
		}
		long[] sorted = keys.toLongArray();
		LongArrays.quickSort(sorted, (a, b) -> Long.compare(chunkDistanceSqr(a, centerX, centerZ), chunkDistanceSqr(b, centerX, centerZ)));
		for (long key : sorted) {
			this.pending.add(key);
		}
	}

	private void scanChunk(long key) {
		LevelChunk chunk = this.level.getChunkSource().getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false);
		if (chunk == null) {
			this.chunks.remove(key);
			return;
		}
		LongOpenHashSet found = new LongOpenHashSet();
		Object2IntOpenHashMap<Block> perBlock = new Object2IntOpenHashMap<>();
		LevelChunkSection[] sections = chunk.getSections();
		int baseX = SectionPos.sectionToBlockCoord(ChunkPos.getX(key));
		int baseZ = SectionPos.sectionToBlockCoord(ChunkPos.getZ(key));
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			if (section.hasOnlyAir() || !section.maybeHas(this.matches)) {
				continue;
			}
			int baseY = SectionPos.sectionToBlockCoord(this.level.getMinSectionY() + index);
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						if (this.matches.test(state)) {
							found.add(BlockPos.asLong(baseX + x, baseY + y, baseZ + z));
							perBlock.addTo(state.getBlock(), 1);
						}
					}
				}
			}
		}
		if (found.isEmpty()) {
			this.chunks.remove(key);
		} else {
			this.chunks.put(key, found);
		}
		for (Object2IntMap.Entry<Block> entry : perBlock.object2IntEntrySet()) {
			this.counts.accept(entry.getKey(), entry.getIntValue());
		}
	}

	@FunctionalInterface
	interface ChunkCounts {
		void accept(Block block, int count);
	}

	private static long chunkDistanceSqr(long key, int centerX, int centerZ) {
		long dx = ChunkPos.getX(key) - centerX;
		long dz = ChunkPos.getZ(key) - centerZ;
		return dx * dx + dz * dz;
	}
}
