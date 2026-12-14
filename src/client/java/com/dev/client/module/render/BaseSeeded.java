package com.dev.client.module.render;

import com.dev.Frayd;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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

final class BaseSeeded {
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frayd BaseFinder");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final int SURFACE_MARGIN = 4;
	private static final int STRUCTURE_MARGIN = 2;
	private static final int RESCAN_CHUNKS = 2;
	private static final int REQUEST_EVERY = 2;
	private static final int MAX_RUNNING = 6;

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
	private int ticks;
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
			return "the End can't be compared against the seed";
		}
		if (ready(this.world) == null || ready(this.structureWorld) == null) {
			return "loading world generation";
		}
		return this.boxes == null ? "working out structures" : null;
	}

	void tick(Minecraft mc, long seed, StructureVersion version, Iterable<Long> loaded, int radius, LongConsumer done) {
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
		if (boxes == null || ++this.ticks % REQUEST_EVERY != 0) {
			return;
		}
		for (long key : loaded) {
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
			SeedWorld.Expected expected = world.expected(x, z);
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
			boolean nether = level.dimension() == Level.NETHER;
			int minSectionY = level.getMinSectionY();
			int myEpoch = this.epoch.get();
			this.running.add(key);
			world.background(() -> {
				Result result;
				try {
					result = compare(expected, sections, minSectionY, inside, x * 16, z * 16, nether);
				} catch (RuntimeException e) {
					Frayd.LOGGER.warn("BaseFinder: seed comparison failed", e);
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
		ResourceKey<Level> dimension = level.dimension();
		if (dimension != Level.OVERWORLD && dimension != Level.NETHER) {
			this.unsupported = true;
			this.world = CompletableFuture.completedFuture(null);
			return;
		}
		this.world = SeedWorld.create(level, seed, "BaseFinder", true);
		LevelHeightAccessor heights = LevelHeightAccessor.create(level.getMinY(), level.getHeight());
		this.structureWorld = StructureData.get(EXECUTOR).thenApplyAsync(data -> StructureWorld.create(data, seed, dimension, heights, version), EXECUTOR);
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
				Frayd.LOGGER.warn("BaseFinder: structure scan failed", error);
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

	private static Result compare(SeedWorld.Expected expected, LevelChunkSection[] sections, int minSectionY, List<BoundingBox> boxes, int baseX,
			int baseZ, boolean nether) {
		int removed = 0;
		int surfaceRemoved = 0;
		int placed = 0;
		int floating = 0;
		long ySum = 0;
		int yCount = 0;
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			int baseY = (minSectionY + index) * 16;
			for (int y = 0; y < 16; y++) {
				int worldY = baseY + y;
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						if (inStructure(boxes, baseX + x, worldY, baseZ + z)) {
							continue;
						}
						int surface = expected.surface(z, x);
						boolean open = expected.isOpen(worldY, z, x);
						BlockState state = section.getBlockState(x, y, z);
						boolean deep = worldY < surface - SURFACE_MARGIN;
						if (state.isAir()) {
							if (open) {
								continue;
							}
							if (deep) {
								if (airNeighbors(sections, index, x, y, z) >= 3) {
									removed++;
									ySum += worldY;
									yCount++;
								}
							} else if (worldY <= surface) {
								surfaceRemoved++;
							}
						} else if (deep && open && placed(state.getBlock(), nether)) {
							placed++;
							ySum += worldY;
							yCount++;
						} else if (deep && !open && survivor(state.getBlock(), nether) && dugAround(expected, sections, index, x, y, z, minSectionY) >= 5) {
							floating++;
						}
					}
				}
			}
		}
		return new Result(removed, surfaceRemoved, placed, floating, yCount > 0 ? (int) (ySum / yCount) : Integer.MIN_VALUE);
	}

	private static boolean inStructure(List<BoundingBox> boxes, int x, int y, int z) {
		for (BoundingBox box : boxes) {
			if (box.isInside(x, y, z)) {
				return true;
			}
		}
		return false;
	}

	private static BlockState at(LevelChunkSection[] sections, int index, int x, int y, int z) {
		if (x < 0 || x > 15 || z < 0 || z > 15) {
			return null;
		}
		while (y < 0) {
			index--;
			y += 16;
		}
		while (y > 15) {
			index++;
			y -= 16;
		}
		return index < 0 || index >= sections.length ? null : sections[index].getBlockState(x, y, z);
	}

	private static int airNeighbors(LevelChunkSection[] sections, int index, int x, int y, int z) {
		int count = 0;
		for (int[] step : STEPS) {
			BlockState next = at(sections, index, x + step[0], y + step[1], z + step[2]);
			if (next != null && next.isAir()) {
				count++;
			}
		}
		return count;
	}

	private static int dugAround(SeedWorld.Expected expected, LevelChunkSection[] sections, int index, int x, int y, int z, int minSectionY) {
		int count = 0;
		int worldY = (minSectionY + index) * 16 + y;
		for (int[] step : STEPS) {
			int nx = x + step[0];
			int nz = z + step[2];
			BlockState next = at(sections, index, nx, y + step[1], nz);
			if (next != null && next.isAir() && !expected.isOpen(worldY + step[1], nz, nx)) {
				count++;
			}
		}
		return count;
	}

	private static boolean placed(Block block, boolean nether) {
		if (block == Blocks.DIRT || block == Blocks.COARSE_DIRT || block == Blocks.COBBLED_DEEPSLATE) {
			return true;
		}
		if (!nether && (block == Blocks.NETHERRACK || block == Blocks.BLACKSTONE)) {
			return true;
		}
		if (nether && block == Blocks.COBBLESTONE) {
			return true;
		}
		return BaseSignals.path(block).endsWith("_planks");
	}

	private static boolean survivor(Block block, boolean nether) {
		String path = BaseSignals.path(block);
		if (path.endsWith("_ore")) {
			return true;
		}
		if (nether) {
			return block == Blocks.SOUL_SAND || block == Blocks.GRAVEL || block == Blocks.MAGMA_BLOCK || block == Blocks.BLACKSTONE
					|| block == Blocks.BASALT;
		}
		return block == Blocks.DIRT || block == Blocks.GRAVEL || block == Blocks.GRANITE || block == Blocks.DIORITE || block == Blocks.ANDESITE
				|| block == Blocks.TUFF || block == Blocks.CLAY || block == Blocks.RAW_IRON_BLOCK || block == Blocks.RAW_COPPER_BLOCK;
	}

	private static final int[][] STEPS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

	record Result(int removed, int surfaceRemoved, int placed, int floating, int y) {
		static final Result EMPTY = new Result(0, 0, 0, 0, Integer.MIN_VALUE);
	}
}
