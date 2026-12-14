package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.module.render.StructureWorld.Found;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

final class SeedMapData {
	static final int TILE_CHUNKS = 32;
	private static final int MAX_IN_FLIGHT = 3;
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frayd SeedMap");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	private final Map<Long, List<Found>> tiles = new ConcurrentHashMap<>();
	private final Set<Long> requested = ConcurrentHashMap.newKeySet();
	private final AtomicInteger epoch = new AtomicInteger();
	private final AtomicInteger inFlight = new AtomicInteger();
	private Long seed;
	private ResourceKey<Level> dimension;
	private StructureVersion version;
	private Set<StructureKind> kinds = Set.of();
	private CompletableFuture<StructureWorld> world;
	private CompletableFuture<BlockPos> spawn;
	private volatile boolean failed;

	void configure(long seed, ResourceKey<Level> dimension, StructureVersion version) {
		if (Objects.equals(this.seed, seed) && dimension == this.dimension && version == this.version && this.world != null) {
			return;
		}
		this.seed = seed;
		this.dimension = dimension;
		this.version = version;
		reset();
		this.spawn = null;
		this.failed = false;
		LevelHeightAccessor heights = dimension == Level.OVERWORLD ? LevelHeightAccessor.create(-64, 384) : LevelHeightAccessor.create(0, 256);
		this.world = StructureData.get(EXECUTOR).thenApplyAsync(data -> StructureWorld.create(data, seed, dimension, heights, version), EXECUTOR);
		this.world.whenComplete((ready, error) -> {
			if (error != null) {
				this.failed = true;
				Frayd.LOGGER.warn("SeedMap Viewer couldn't set up world generation", error);
			}
		});
	}

	void setKinds(Set<StructureKind> kinds) {
		if (!kinds.equals(this.kinds)) {
			this.kinds = Set.copyOf(kinds);
			reset();
		}
	}

	private void reset() {
		this.epoch.incrementAndGet();
		this.tiles.clear();
		this.requested.clear();
	}

	StructureWorld ready() {
		return this.world != null && this.world.isDone() && !this.world.isCompletedExceptionally() ? this.world.join() : null;
	}

	BlockPos predictedSpawn() {
		StructureWorld ready = ready();
		if (ready == null || ready.dimension() != Level.OVERWORLD) {
			return null;
		}
		if (this.spawn == null) {
			this.spawn = CompletableFuture.supplyAsync(() -> {
				ChunkPos chunk = new ChunkPos(ready.randomState().sampler().findSpawnPosition());
				return chunk.getMiddleBlockPosition(ready.generator().getSeaLevel());
			}, EXECUTOR);
		}
		return this.spawn.isDone() && !this.spawn.isCompletedExceptionally() ? this.spawn.join() : null;
	}

	boolean isLoading() {
		return this.world == null || !this.world.isDone();
	}

	boolean isFailed() {
		return this.failed;
	}

	boolean isBusy() {
		return this.inFlight.get() > 0;
	}

	List<Found> visible(int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, int centerChunkX, int centerChunkZ) {
		List<Found> found = new ArrayList<>();
		StructureWorld ready = ready();
		int minTileX = Math.floorDiv(minChunkX, TILE_CHUNKS);
		int minTileZ = Math.floorDiv(minChunkZ, TILE_CHUNKS);
		int maxTileX = Math.floorDiv(maxChunkX, TILE_CHUNKS);
		int maxTileZ = Math.floorDiv(maxChunkZ, TILE_CHUNKS);
		List<long[]> missing = new ArrayList<>();
		for (int tileX = minTileX; tileX <= maxTileX; tileX++) {
			for (int tileZ = minTileZ; tileZ <= maxTileZ; tileZ++) {
				long key = ChunkPos.asLong(tileX, tileZ);
				List<Found> tile = this.tiles.get(key);
				if (tile != null) {
					found.addAll(tile);
				} else if (ready != null && !this.requested.contains(key)) {
					long dx = tileX * (long) TILE_CHUNKS + TILE_CHUNKS / 2 - centerChunkX;
					long dz = tileZ * (long) TILE_CHUNKS + TILE_CHUNKS / 2 - centerChunkZ;
					missing.add(new long[]{key, dx * dx + dz * dz});
				}
			}
		}
		if (ready != null && !missing.isEmpty()) {
			missing.sort(Comparator.comparingLong(entry -> entry[1]));
			for (long[] entry : missing) {
				if (this.inFlight.get() >= MAX_IN_FLIGHT) {
					break;
				}
				request(ready, entry[0]);
			}
		}
		return found;
	}

	private void request(StructureWorld world, long key) {
		this.requested.add(key);
		this.inFlight.incrementAndGet();
		int myEpoch = this.epoch.get();
		Set<StructureKind> wanted = this.kinds;
		int tileX = ChunkPos.getX(key);
		int tileZ = ChunkPos.getZ(key);
		CompletableFuture.supplyAsync(() -> {
			if (this.epoch.get() != myEpoch) {
				return null;
			}
			int minX = tileX * TILE_CHUNKS;
			int minZ = tileZ * TILE_CHUNKS;
			return world.inArea(wanted, minX, minZ, minX + TILE_CHUNKS - 1, minZ + TILE_CHUNKS - 1, () -> this.epoch.get() != myEpoch);
		}, EXECUTOR).whenComplete((found, error) -> {
			this.inFlight.decrementAndGet();
			if (error != null) {
				Frayd.LOGGER.warn("SeedMap Viewer: tile failed", error);
			}
			if (this.epoch.get() != myEpoch) {
				return;
			}
			if (error != null) {
				this.tiles.put(key, List.of());
			} else if (found != null) {
				this.tiles.put(key, List.copyOf(found));
			} else {
				this.requested.remove(key);
			}
		});
	}
}
