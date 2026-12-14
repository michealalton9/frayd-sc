package com.dev.client.module.render;

import com.dev.Frayd;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongConsumer;

final class TrailCompare {
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frayd PlayerDi Esti");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final int BELOW_GROUND = 3;
	private static final int ABOVE_GROUND = 36;
	private static final int STRUCTURE_MARGIN = 2;
	private static final int RESCAN_CHUNKS = 2;
	private static final int MAX_RUNNING = 6;
	private static final Set<Block> NATURAL_SOLIDS = Set.of(Blocks.SNOW, Blocks.SNOW_BLOCK, Blocks.POWDER_SNOW, Blocks.ICE, Blocks.FROSTED_ICE,
			Blocks.OBSIDIAN, Blocks.COBBLESTONE, Blocks.STONE, Blocks.BASALT, Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL, Blocks.SUSPICIOUS_SAND,
			Blocks.SUSPICIOUS_GRAVEL, Blocks.CACTUS, Blocks.BAMBOO, Blocks.POINTED_DRIPSTONE, Blocks.MOSS_BLOCK, Blocks.MUD);
	private static final Set<Block> SOIL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.PODZOL, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT,
			Blocks.MYCELIUM);

	private final AtomicInteger epoch = new AtomicInteger();
	private final Long2ObjectOpenHashMap<Result> results = new Long2ObjectOpenHashMap<>();
	private final LongOpenHashSet running = new LongOpenHashSet();
	private CompletableFuture<SeedWorld> world;
	private CompletableFuture<StructureWorld> structureWorld;
	private volatile List<BoundingBox> boxes;
	private ChunkPos boxesAt;
	private boolean boxing;
	private long seed;
	private ClientLevel level;
	private StructureVersion version;
	private boolean unsupported;

	void reset() {
		this.epoch.incrementAndGet();
		SeedWorld world = ready(this.world);
		if (world != null) {
			world.close();
		}
		this.world = null;
		this.structureWorld = null;
		this.boxes = null;
		this.boxesAt = null;
		this.boxing = false;
		this.results.clear();
		this.running.clear();
		this.level = null;
		this.unsupported = false;
	}

	Result result(long key) {
		return this.results.get(key);
	}

	void invalidate(long key) {
		this.results.remove(key);
	}

	String status() {
		if (this.unsupported) {
			return "Compare only works in the Overworld, using CleanSearch here";
		}
		if (ready(this.world) == null || ready(this.structureWorld) == null) {
			return "loading world generation";
		}
		return this.boxes == null ? "working out structures" : null;
	}

	boolean unsupported() {
		return this.unsupported;
	}

	void tick(Minecraft mc, long seed, StructureVersion version, Iterable<Long> scanned, int radius, LongConsumer done) {
		ClientLevel level = mc.level;
		if (level != this.level || seed != this.seed || version != this.version || this.world == null) {
			reset();
			this.level = level;
			this.seed = seed;
			this.version = version;
			start(level, seed, version);
		}
		if (this.unsupported) {
			return;
		}
		SeedWorld world = ready(this.world);
		StructureWorld structures = ready(this.structureWorld);
		if (world == null || structures == null) {
			return;
		}
		ChunkPos center = mc.player.chunkPosition();
		world.track(center.x, center.z, radius);
		updateBoxes(structures, center, radius);
		List<BoundingBox> boxes = this.boxes;
		if (boxes == null) {
			return;
		}
		for (long key : scanned) {
			if (this.running.size() >= MAX_RUNNING) {
				return;
			}
			if (this.results.containsKey(key) || this.running.contains(key)) {
				continue;
			}
			int x = ChunkPos.getX(key);
			int z = ChunkPos.getZ(key);
			if (Math.max(Math.abs(x - center.x), Math.abs(z - center.z)) > radius) {
				continue;
			}
			SeedWorld.Surface expected = world.surface(x, z);
			if (expected == null) {
				continue;
			}
			LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
			if (chunk == null) {
				continue;
			}
			LevelChunkSection[] source = chunk.getSections();
			LevelChunkSection[] sections = new LevelChunkSection[source.length];
			for (int i = 0; i < source.length; i++) {
				sections[i] = source[i].copy();
			}
			List<BoundingBox> inside = new ArrayList<>();
			BoundingBox area = new BoundingBox(x * 16, level.getMinY(), z * 16, x * 16 + 15, level.getMaxY(), z * 16 + 15);
			for (BoundingBox box : boxes) {
				BoundingBox grown = box.inflatedBy(STRUCTURE_MARGIN);
				if (grown.intersects(area)) {
					inside.add(grown);
				}
			}
			int minY = level.getMinY();
			int myEpoch = this.epoch.get();
			this.running.add(key);
			world.background(() -> {
				Result result;
				try {
					result = compare(expected, sections, minY, inside, x * 16, z * 16);
				} catch (RuntimeException e) {
					Frayd.LOGGER.warn("PlayerDi Esti: seed comparison failed", e);
					result = Result.EMPTY;
				}
				Result finished = result;
				Minecraft.getInstance().execute(() -> {
					if (this.epoch.get() != myEpoch) {
						return;
					}
					this.running.remove(key);
					this.results.put(key, finished);
					done.accept(key);
				});
			});
		}
	}

	private void start(ClientLevel level, long seed, StructureVersion version) {
		if (level.dimension() != Level.OVERWORLD) {
			this.unsupported = true;
			this.world = CompletableFuture.completedFuture(null);
			return;
		}
		this.world = SeedWorld.create(level, seed, "PlayerDi Esti", false, true);
		LevelHeightAccessor heights = LevelHeightAccessor.create(level.getMinY(), level.getHeight());
		this.structureWorld = StructureData.get(EXECUTOR)
				.thenApplyAsync(data -> StructureWorld.create(data, seed, Level.OVERWORLD, heights, version), EXECUTOR);
	}

	private void updateBoxes(StructureWorld structures, ChunkPos center, int radius) {
		boolean moved = this.boxesAt == null || Math.max(Math.abs(center.x - this.boxesAt.x), Math.abs(center.z - this.boxesAt.z)) >= RESCAN_CHUNKS;
		if (this.boxing || !moved) {
			return;
		}
		this.boxing = true;
		this.boxesAt = center;
		int reach = radius + 8;
		int myEpoch = this.epoch.get();
		Set<StructureKind> kinds = new HashSet<>();
		for (StructureKind kind : StructureKind.REGISTRY) {
			if (this.version == null || !this.version.hides(kind)) {
				kinds.add(kind);
			}
		}
		CompletableFuture.supplyAsync(() -> structures.inArea(kinds, center.x - reach, center.z - reach, center.x + reach, center.z + reach,
				() -> this.epoch.get() != myEpoch), EXECUTOR).whenComplete((found, error) -> Minecraft.getInstance().execute(() -> {
			if (this.epoch.get() != myEpoch) {
				return;
			}
			this.boxing = false;
			if (error != null) {
				Frayd.LOGGER.warn("PlayerDi Esti: structure scan failed", error);
				return;
			}
			List<BoundingBox> list = new ArrayList<>(found.size());
			for (StructureWorld.Found start : found) {
				list.add(start.box());
			}
			List<BoundingBox> old = this.boxes;
			this.boxes = List.copyOf(list);
			if (old != null) {
				Set<BoundingBox> known = new HashSet<>(old);
				for (BoundingBox box : this.boxes) {
					if (!known.contains(box)) {
						forget(box.inflatedBy(STRUCTURE_MARGIN));
					}
				}
			}
		}));
	}

	private void forget(BoundingBox box) {
		for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
			for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
				this.results.remove(ChunkPos.asLong(x, z));
			}
		}
	}

	private static <T> T ready(CompletableFuture<T> future) {
		return future != null && future.isDone() && !future.isCompletedExceptionally() ? future.join() : null;
	}

	private static Result compare(SeedWorld.Surface expected, LevelChunkSection[] sections, int minY, List<BoundingBox> boxes, int baseX, int baseZ) {
		Counts counts = new Counts();
		int maxY = minY + sections.length * 16 - 1;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int ground = expected.ground(z, x);
				int from = Math.max(minY, ground - BELOW_GROUND);
				int to = Math.min(maxY, ground + ABOVE_GROUND);
				boolean columnBoxed = columnBoxed(boxes, baseX + x, baseZ + z);
				for (int y = from; y <= to; y++) {
					if (columnBoxed && inStructure(boxes, baseX + x, y, baseZ + z)) {
						continue;
					}
					BlockState want = expected.state(x, y, z);
					BlockState have = sections[(y - minY) >> 4].getBlockState(x, (y - minY) & 15, z);
					counts.check(want, have, y, ground);
				}
			}
		}
		return counts.result();
	}

	private static boolean columnBoxed(List<BoundingBox> boxes, int x, int z) {
		for (BoundingBox box : boxes) {
			if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) {
				return true;
			}
		}
		return false;
	}

	private static boolean inStructure(List<BoundingBox> boxes, int x, int y, int z) {
		for (BoundingBox box : boxes) {
			if (box.isInside(x, y, z)) {
				return true;
			}
		}
		return false;
	}

	private static Block family(Block block) {
		if (block == Blocks.KELP_PLANT) {
			return Blocks.KELP;
		}
		if (block == Blocks.WEEPING_VINES_PLANT) {
			return Blocks.WEEPING_VINES;
		}
		if (block == Blocks.TWISTING_VINES_PLANT) {
			return Blocks.TWISTING_VINES;
		}
		if (block == Blocks.CAVE_VINES_PLANT) {
			return Blocks.CAVE_VINES;
		}
		return block;
	}

	private static boolean growable(Block block) {
		Block family = family(block);
		return family == Blocks.KELP || family == Blocks.WEEPING_VINES || family == Blocks.TWISTING_VINES || family == Blocks.CAVE_VINES
				|| block == Blocks.SUGAR_CANE || block == Blocks.CACTUS || block == Blocks.BAMBOO || block == Blocks.VINE || block == Blocks.COCOA;
	}

	private static boolean canStillGrow(BlockState state) {
		if (state.getBlock() instanceof GrowingPlantHeadBlock && state.hasProperty(GrowingPlantHeadBlock.AGE)) {
			return state.getValue(GrowingPlantHeadBlock.AGE) < GrowingPlantHeadBlock.MAX_AGE;
		}
		return state.is(Blocks.COCOA) && state.getValue(CocoaBlock.AGE) < CocoaBlock.MAX_AGE;
	}

	private static int age(BlockState state) {
		if (state.hasProperty(BlockStateProperties.AGE_25)) {
			return state.getValue(BlockStateProperties.AGE_25);
		}
		if (state.hasProperty(BlockStateProperties.AGE_2)) {
			return state.getValue(BlockStateProperties.AGE_2);
		}
		if (state.hasProperty(BlockStateProperties.AGE_15)) {
			return state.getValue(BlockStateProperties.AGE_15);
		}
		return 0;
	}

	private static boolean naturalLog(Block block) {
		String path = BaseSignals.path(block);
		return !path.startsWith("stripped_") && (path.endsWith("_log") || path.endsWith("_wood") || path.endsWith("_stem") || path.endsWith("_hyphae"));
	}

	private static boolean open(BlockState state) {
		return state.isAir() || !state.getFluidState().isEmpty() && !state.blocksMotion();
	}

	private static final class Counts {
		private int logsGone;
		private int logsExtra;
		private int leavesGone;
		private int dug;
		private int placed;
		private int paths;
		private int grown;
		private int ungrown;
		private int harvested;
		private long ySum;
		private int yCount;

		void check(BlockState want, BlockState have, int y, int ground) {
			if (want == have) {
				if (canStillGrow(want)) {
					this.ungrown++;
				}
				return;
			}
			Block wantBlock = want.getBlock();
			Block haveBlock = have.getBlock();
			boolean wantGrows = growable(wantBlock);
			boolean haveGrows = growable(haveBlock);
			if (wantGrows && haveGrows && family(wantBlock) == family(haveBlock)) {
				if (wantBlock != haveBlock || age(have) > age(want)) {
					this.grown++;
				}
				return;
			}
			if (haveGrows && (open(want) || !want.blocksMotion() && !wantGrows)) {
				this.grown++;
				return;
			}
			if (wantGrows && open(have)) {
				this.harvested++;
				mark(y);
				return;
			}
			if (wantBlock == Blocks.DIRT && haveBlock == Blocks.GRASS_BLOCK) {
				this.grown++;
				return;
			}
			if (naturalLog(wantBlock)) {
				if (!naturalLog(haveBlock)) {
					this.logsGone++;
					mark(y);
				}
				return;
			}
			if (naturalLog(haveBlock)) {
				this.logsExtra++;
				return;
			}
			if (wantBlock instanceof LeavesBlock) {
				if (have.isAir()) {
					this.leavesGone++;
				}
				return;
			}
			if (haveBlock instanceof LeavesBlock) {
				return;
			}
			if (SOIL.contains(wantBlock) && (haveBlock == Blocks.DIRT_PATH || haveBlock == Blocks.FARMLAND)) {
				this.paths++;
				mark(y);
				return;
			}
			if (want.blocksMotion() && open(have)) {
				if (y >= ground - BELOW_GROUND) {
					this.dug++;
					mark(y);
				}
				return;
			}
			if ((open(want) || !want.blocksMotion()) && have.blocksMotion() && !NATURAL_SOLIDS.contains(haveBlock)) {
				this.placed++;
				mark(y);
			}
		}

		private void mark(int y) {
			this.ySum += y;
			this.yCount++;
		}

		Result result() {
			return new Result(Math.max(0, this.logsGone - this.logsExtra), this.leavesGone, this.dug, this.placed, this.paths, this.grown, this.ungrown,
					this.harvested, this.yCount > 0 ? (int) (this.ySum / this.yCount) : Integer.MIN_VALUE);
		}
	}

	record Result(int cutLogs, int leavesGone, int dug, int placed, int paths, int grown, int ungrown, int harvested, int y) {
		static final Result EMPTY = new Result(0, 0, 0, 0, 0, 0, 0, 0, Integer.MIN_VALUE);
	}
}
