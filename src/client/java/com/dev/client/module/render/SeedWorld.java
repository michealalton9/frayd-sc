package com.dev.client.module.render;

import com.dev.client.hook.Access;
import com.dev.client.module.ToggleNotifications;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class SeedWorld {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final int THREADS = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
	private static final PriorityBlockingQueue<Job> QUEUE = new PriorityBlockingQueue<>();
	private static final AtomicLong ORDER = new AtomicLong();
	private static HolderLookup.Provider registries;

	static {
		for (int i = 0; i < THREADS; i++) {
			Thread thread = new Thread(SeedWorld::work, "Frayd Brute " + i);
			thread.setDaemon(true);
			thread.setPriority(Thread.NORM_PRIORITY - 2);
			thread.start();
		}
	}

	private final long seed;
	private final long zoomSeed;
	private final LevelHeightAccessor heights;
	private final RegistryAccess registryAccess;
	private final DimensionType dimensionType;
	private final NoiseBasedChunkGenerator generator;
	private final NoiseGeneratorSettings settings;
	private final BiomeSource biomeSource;
	private final RandomState randomState;
	private final List<FeatureSorter.StepFeatureData> steps;
	private final int lastStep;
	private final PalettedContainerFactory containers;
	private final StructureManager structures;
	private final Map<Long, CompletableFuture<SeedChunk>> terrain = new HashMap<>();
	private final Map<Long, CompletableFuture<Map<Long, PredictedOres>>> decorations = new HashMap<>();
	private final Map<Long, CompletableFuture<PredictedOres>> results = new HashMap<>();
	private final Map<Long, BiomeGenerationSettings> carverBiomes = new ConcurrentHashMap<>();
	private final AtomicBoolean failed = new AtomicBoolean();
	private volatile boolean closed;
	private volatile int centerX;
	private volatile int centerZ;
	private volatile int keep = Integer.MAX_VALUE;

	private SeedWorld(long seed, ResourceKey<LevelStem> stem, LevelHeightAccessor heights, RegistryAccess registryAccess,
			DimensionType dimensionType, int lastStep) {
		this.seed = seed;
		this.zoomSeed = BiomeManager.obfuscateSeed(seed);
		this.heights = heights;
		this.registryAccess = registryAccess;
		this.dimensionType = dimensionType;
		this.lastStep = lastStep;
		HolderLookup.Provider lookup = registries();
		LevelStem dimension = lookup.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).value()
				.createWorldDimensions().dimensions().get(stem);
		if (!(dimension.generator() instanceof NoiseBasedChunkGenerator noise)) {
			throw new IllegalStateException("Not a noise generator: " + stem);
		}
		this.generator = noise;
		this.settings = noise.generatorSettings().value();
		this.biomeSource = noise.getBiomeSource();
		this.randomState = RandomState.create(this.settings, lookup.lookupOrThrow(Registries.NOISE), seed);
		this.steps = Access.featuresPerStep(noise);
		HolderLookup.RegistryLookup<Biome> biomes = lookup.lookupOrThrow(Registries.BIOME);
		Map<ResourceKey<Biome>, Holder<Biome>> used = new HashMap<>();
		this.biomeSource.possibleBiomes().forEach(holder -> holder.unwrapKey().ifPresent(key -> used.put(key, holder)));
		BiomeIds ids = new BiomeIds(biomes.listElements().<Holder<Biome>>map(holder -> used.getOrDefault(holder.key(), holder)).toList());
		this.containers = new PalettedContainerFactory(Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY), Blocks.AIR.defaultBlockState(),
				null, Strategy.createForBiomes(ids), biomes.getOrThrow(Biomes.PLAINS), null);
		this.structures = new StructureManager(null, null, null) {
			@Override
			public List<StructureStart> startsForStructure(ChunkPos pos, Predicate<Structure> predicate) {
				return List.of();
			}
		};
	}

	static CompletableFuture<SeedWorld> create(ClientLevel level, long seed) {
		ResourceKey<LevelStem> stem = level.dimension() == Level.OVERWORLD ? LevelStem.OVERWORLD
				: level.dimension() == Level.NETHER ? LevelStem.NETHER : null;
		if (stem == null) {
			return CompletableFuture.completedFuture(null);
		}
		LevelHeightAccessor heights = LevelHeightAccessor.create(level.getMinY(), level.getHeight());
		RegistryAccess access = level.registryAccess();
		DimensionType type = level.dimensionType();
		int lastStep = (stem == LevelStem.NETHER ? GenerationStep.Decoration.UNDERGROUND_DECORATION : GenerationStep.Decoration.UNDERGROUND_ORES).ordinal();
		return CompletableFuture.supplyAsync(() -> new SeedWorld(seed, stem, heights, access, type, lastStep), executor(-1))
				.whenComplete((world, error) -> {
					if (error != null) {
						LOGGER.error("Frayd: Xray (Brute) couldn't set up world generation", error);
						Minecraft.getInstance().execute(() -> ToggleNotifications.info("Xray (Brute): couldn't set up world generation, see the log."));
					}
				});
	}

	private static synchronized HolderLookup.Provider registries() {
		if (registries == null) {
			registries = VanillaRegistries.createLookup();
		}
		return registries;
	}

	long seed() {
		return this.seed;
	}

	long zoomSeed() {
		return this.zoomSeed;
	}

	LevelHeightAccessor heights() {
		return this.heights;
	}

	RegistryAccess registryAccess() {
		return this.registryAccess;
	}

	DimensionType dimensionType() {
		return this.dimensionType;
	}

	NoiseBasedChunkGenerator generator() {
		return this.generator;
	}

	RandomState randomState() {
		return this.randomState;
	}

	Holder<Biome> biomeAt(int quartX, int quartY, int quartZ) {
		return this.biomeSource.getNoiseBiome(quartX, quartY, quartZ, this.randomState.sampler());
	}

	void close() {
		this.closed = true;
	}

	void track(int x, int z, int radius) {
		this.centerX = x;
		this.centerZ = z;
		this.keep = radius + 3;
		this.results.keySet().removeIf(key -> distance(key) > radius + 1);
		this.decorations.keySet().removeIf(key -> distance(key) > radius + 2);
		this.terrain.keySet().removeIf(key -> distance(key) > radius + 3);
		this.carverBiomes.keySet().removeIf(key -> distance(key) > radius + 12);
	}

	PredictedOres request(int x, int z) {
		CompletableFuture<PredictedOres> future = live(this.results, ChunkPos.asLong(x, z), () -> startResult(x, z));
		return future.isDone() && !future.isCompletedExceptionally() ? future.join() : null;
	}

	SeedChunk terrainNow(int x, int z) {
		CompletableFuture<SeedChunk> future = this.terrain.get(ChunkPos.asLong(x, z));
		return future != null && future.isDone() && !future.isCompletedExceptionally() ? future.join() : null;
	}

	void background(Runnable task) {
		executor(-1).execute(task);
	}

	private int distance(long key) {
		return distance(ChunkPos.getX(key), ChunkPos.getZ(key));
	}

	private int distance(int x, int z) {
		return Math.max(Math.abs(x - this.centerX), Math.abs(z - this.centerZ));
	}

	private boolean skip(int x, int z) {
		return this.closed || distance(x, z) > this.keep;
	}

	private static <T> CompletableFuture<T> live(Map<Long, CompletableFuture<T>> map, long key, Supplier<CompletableFuture<T>> start) {
		CompletableFuture<T> future = map.get(key);
		if (future == null || future.isDone() && !future.isCompletedExceptionally() && future.join() == null) {
			future = start.get();
			map.put(key, future);
		}
		return future;
	}

	private CompletableFuture<PredictedOres> startResult(int x, int z) {
		long key = ChunkPos.asLong(x, z);
		List<CompletableFuture<Map<Long, PredictedOres>>> parts = new ArrayList<>(9);
		parts.add(decoration(x, z));
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx != 0 || dz != 0) {
					parts.add(decoration(x + dx, z + dz));
				}
			}
		}
		return CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new)).thenApplyAsync(ignored -> {
			if (skip(x, z)) {
				return null;
			}
			List<PredictedOres> pieces = new ArrayList<>(parts.size());
			for (CompletableFuture<Map<Long, PredictedOres>> part : parts) {
				Map<Long, PredictedOres> map = part.join();
				if (map == null) {
					return null;
				}
				pieces.add(map.get(key));
			}
			return PredictedOres.merge(pieces);
		}, executor(distance(x, z)));
	}

	private CompletableFuture<Map<Long, PredictedOres>> decoration(int x, int z) {
		return live(this.decorations, ChunkPos.asLong(x, z), () -> {
			List<CompletableFuture<SeedChunk>> parts = new ArrayList<>(9);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					parts.add(terrain(x + dx, z + dz));
				}
			}
			return CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new)).thenApplyAsync(ignored -> {
				if (skip(x, z)) {
					return null;
				}
				SeedChunk[] chunks = new SeedChunk[parts.size()];
				for (int i = 0; i < chunks.length; i++) {
					SeedChunk chunk = parts.get(i).join();
					if (chunk == null) {
						return null;
					}
					chunks[i] = chunk.copy();
				}
				return guard(() -> decorate(new ChunkPos(x, z), chunks));
			}, executor(distance(x, z)));
		});
	}

	private CompletableFuture<SeedChunk> terrain(int x, int z) {
		return live(this.terrain, ChunkPos.asLong(x, z), () -> CompletableFuture.supplyAsync(
				() -> skip(x, z) ? null : guard(() -> generate(new ChunkPos(x, z))), executor(distance(x, z) + 2)));
	}

	private <T> T guard(Supplier<T> task) {
		try {
			return task.get();
		} catch (RuntimeException | LinkageError e) {
			if (this.failed.compareAndSet(false, true)) {
				LOGGER.error("Frayd: Xray (Brute) world generation failed", e);
				Minecraft.getInstance().execute(() -> ToggleNotifications.info("Xray (Brute): world generation failed, see the log."));
			}
			throw e;
		}
	}

	private SeedChunk generate(ChunkPos pos) {
		SeedChunk chunk = new SeedChunk(pos, this.heights, this.containers);
		Blender blender = Blender.empty();
		Access.createBiomes(this.generator, blender, this.randomState, this.structures, chunk);
		chunk.setPersistedStatus(ChunkStatus.BIOMES);
		NoiseSettings noise = this.settings.noiseSettings().clampToHeightAccessor(chunk.getHeightAccessorForGeneration());
		int cellHeight = noise.getCellHeight();
		int cells = Mth.floorDiv(noise.height(), cellHeight);
		if (cells > 0) {
			Access.fillNoise(this.generator, blender, this.structures, this.randomState, chunk, Mth.floorDiv(noise.minY(), cellHeight), cells);
		}
		chunk.setPersistedStatus(ChunkStatus.NOISE);
		BiomeManager surfaceBiomes = new BiomeManager((x, y, z) -> noiseBiome(chunk, x, y, z), this.zoomSeed);
		this.generator.buildSurface(chunk, new WorldGenerationContext(this.generator, chunk), this.randomState, this.structures, surfaceBiomes, null,
				blender);
		chunk.setPersistedStatus(ChunkStatus.SURFACE);
		carve(chunk);
		chunk.setPersistedStatus(ChunkStatus.CARVERS);
		chunk.finish();
		return chunk;
	}

	private Holder<Biome> noiseBiome(SeedChunk chunk, int x, int y, int z) {
		ChunkPos pos = chunk.getPos();
		if (QuartPos.toSection(x) == pos.x && QuartPos.toSection(z) == pos.z) {
			return chunk.getNoiseBiome(x, y, z);
		}
		int minY = QuartPos.fromBlock(this.heights.getMinY());
		int maxY = minY + QuartPos.fromBlock(this.heights.getHeight()) - 1;
		return biomeAt(x, Mth.clamp(y, minY, maxY), z);
	}

	private void carve(SeedChunk chunk) {
		NoiseChunk noise = chunk.getOrCreateNoiseChunk(ignored -> {
			throw new IllegalStateException("No noise chunk");
		});
		ChunkPos pos = chunk.getPos();
		BiomeManager biomes = new BiomeManager(this::biomeAt, this.zoomSeed);
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
		CarvingContext context = new CarvingContext(this.generator, this.registryAccess, chunk.getHeightAccessorForGeneration(), noise,
				this.randomState, this.settings.surfaceRule());
		for (int dx = -8; dx <= 8; dx++) {
			for (int dz = -8; dz <= 8; dz++) {
				ChunkPos source = new ChunkPos(pos.x + dx, pos.z + dz);
				int index = 0;
				for (Holder<ConfiguredWorldCarver<?>> holder : carverSettings(source).getCarvers()) {
					ConfiguredWorldCarver<?> carver = holder.value();
					random.setLargeFeatureSeed(this.seed + index, source.x, source.z);
					if (carver.isStartChunk(random)) {
						carver.carve(context, chunk, biomes::getBiome, random, noise.aquifer(), source, chunk.getOrCreateCarvingMask());
					}
					index++;
				}
			}
		}
	}

	private BiomeGenerationSettings carverSettings(ChunkPos pos) {
		return this.carverBiomes.computeIfAbsent(pos.toLong(), key -> this.generator.getBiomeGenerationSettings(
				biomeAt(QuartPos.fromBlock(pos.getMinBlockX()), 0, QuartPos.fromBlock(pos.getMinBlockZ()))));
	}

	private Map<Long, PredictedOres> decorate(ChunkPos center, SeedChunk[] chunks) {
		SeedLevel level = new SeedLevel(this, center, chunks);
		BlockPos origin = new BlockPos(center.getMinBlockX(), this.heights.getMinY(), center.getMinBlockZ());
		WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(RandomSupport.generateUniqueSeed()));
		long decorationSeed = random.setDecorationSeed(this.seed, origin.getX(), origin.getZ());
		Set<Holder<Biome>> biomes = new HashSet<>();
		for (SeedChunk chunk : chunks) {
			for (LevelChunkSection section : chunk.getSections()) {
				section.getBiomes().getAll(biomes::add);
			}
		}
		biomes.retainAll(this.biomeSource.possibleBiomes());
		for (int step = 0; step <= this.lastStep && step < this.steps.size(); step++) {
			FeatureSorter.StepFeatureData data = this.steps.get(step);
			IntSet indices = new IntArraySet();
			for (Holder<Biome> biome : biomes) {
				List<HolderSet<PlacedFeature>> features = this.generator.getBiomeGenerationSettings(biome).features();
				if (step < features.size()) {
					features.get(step).stream().map(Holder::value).forEach(feature -> indices.add(data.indexMapping().applyAsInt(feature)));
				}
			}
			int[] sorted = indices.toIntArray();
			Arrays.sort(sorted);
			for (int index : sorted) {
				random.setFeatureSeed(decorationSeed, index, step);
				try {
					data.features().get(index).placeWithBiomeCheck(level, this.generator, random, origin);
				} catch (RuntimeException ignored) {
				}
			}
		}
		Map<Long, PredictedOres> out = new HashMap<>();
		for (SeedChunk chunk : chunks) {
			out.put(chunk.getPos().toLong(), PredictedOres.scan(chunk));
		}
		return out;
	}

	private static Executor executor(int priority) {
		return task -> QUEUE.add(new Job(priority, ORDER.incrementAndGet(), task));
	}

	private static void work() {
		while (true) {
			Job job;
			try {
				job = QUEUE.take();
			} catch (InterruptedException e) {
				return;
			}
			try {
				job.task().run();
			} catch (Throwable e) {
				LOGGER.error("Frayd: Xray (Brute) task failed", e);
			}
		}
	}

	private record Job(int priority, long order, Runnable task) implements Comparable<Job> {
		@Override
		public int compareTo(Job other) {
			int byPriority = Integer.compare(this.priority, other.priority);
			return byPriority != 0 ? byPriority : Long.compare(this.order, other.order);
		}
	}
}
