package com.dev.client.module.render;

import com.dev.client.hook.Access;
import com.dev.client.module.ToggleNotifications;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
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
	private static final int SURFACE_FROM = 16;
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
	private final Map<Long, CompletableFuture<Map<Long, Decorated>>> decorations = new HashMap<>();
	private final Map<Long, CompletableFuture<PredictedOres>> results = new HashMap<>();
	private final Map<Long, CompletableFuture<Expected>> expectations = new HashMap<>();
	private final Map<Long, CompletableFuture<Surface>> surfaces = new HashMap<>();
	private final String label;
	private final boolean openSpace;
	private final boolean vegetation;
	private final Map<Long, BiomeGenerationSettings> carverBiomes = new ConcurrentHashMap<>();
	private final AtomicBoolean failed = new AtomicBoolean();
	private volatile boolean closed;
	private volatile int centerX;
	private volatile int centerZ;
	private volatile int keep = Integer.MAX_VALUE;

	private SeedWorld(long seed, ResourceKey<LevelStem> stem, LevelHeightAccessor heights, RegistryAccess registryAccess,
			DimensionType dimensionType, int lastStep, String label, boolean openSpace, boolean vegetation) {
		this.seed = seed;
		this.label = label;
		this.openSpace = openSpace;
		this.vegetation = vegetation;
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
		return create(level, seed, "Xray (Brute)", false);
	}

	static CompletableFuture<SeedWorld> create(ClientLevel level, long seed, String label, boolean openSpace) {
		return create(level, seed, label, openSpace, false);
	}

	static CompletableFuture<SeedWorld> create(ClientLevel level, long seed, String label, boolean openSpace, boolean vegetation) {
		ResourceKey<LevelStem> stem = level.dimension() == Level.OVERWORLD ? LevelStem.OVERWORLD
				: level.dimension() == Level.NETHER ? LevelStem.NETHER : null;
		if (stem == null) {
			return CompletableFuture.completedFuture(null);
		}
		LevelHeightAccessor heights = LevelHeightAccessor.create(level.getMinY(), level.getHeight());
		RegistryAccess access = level.registryAccess();
		DimensionType type = level.dimensionType();
		int lastStep = vegetation ? Integer.MAX_VALUE
				: (stem == LevelStem.NETHER ? GenerationStep.Decoration.UNDERGROUND_DECORATION : GenerationStep.Decoration.UNDERGROUND_ORES).ordinal();
		return CompletableFuture.supplyAsync(() -> new SeedWorld(seed, stem, heights, access, type, lastStep, label, openSpace, vegetation), executor(-1))
				.whenComplete((world, error) -> {
					if (error != null) {
						LOGGER.error("Frayd: " + label + " couldn't set up world generation", error);
						Minecraft.getInstance().execute(() -> ToggleNotifications.info(label + ": couldn't set up world generation, see the log."));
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
		this.expectations.keySet().removeIf(key -> distance(key) > radius + 1);
		this.surfaces.keySet().removeIf(key -> distance(key) > radius + 1);
		this.decorations.keySet().removeIf(key -> distance(key) > radius + 2);
		this.terrain.keySet().removeIf(key -> distance(key) > radius + 3);
		this.carverBiomes.keySet().removeIf(key -> distance(key) > radius + 12);
	}

	PredictedOres request(int x, int z) {
		CompletableFuture<PredictedOres> future = live(this.results, ChunkPos.asLong(x, z), () -> startResult(x, z));
		return future.isDone() && !future.isCompletedExceptionally() ? future.join() : null;
	}

	Expected expected(int x, int z) {
		CompletableFuture<Expected> future = live(this.expectations, ChunkPos.asLong(x, z), () -> startExpected(x, z));
		return future.isDone() && !future.isCompletedExceptionally() ? future.join() : null;
	}

	Surface surface(int x, int z) {
		CompletableFuture<Surface> future = live(this.surfaces, ChunkPos.asLong(x, z), () -> startSurface(x, z));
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
		List<CompletableFuture<Map<Long, Decorated>>> parts = new ArrayList<>(9);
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
			for (CompletableFuture<Map<Long, Decorated>> part : parts) {
				Map<Long, Decorated> map = part.join();
				if (map == null) {
					return null;
				}
				pieces.add(map.get(key).ores());
			}
			return PredictedOres.merge(pieces);
		}, executor(distance(x, z)));
	}

	private CompletableFuture<Expected> startExpected(int x, int z) {
		long key = ChunkPos.asLong(x, z);
		List<CompletableFuture<Map<Long, Decorated>>> parts = new ArrayList<>(9);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				parts.add(decoration(x + dx, z + dz));
			}
		}
		CompletableFuture<SeedChunk> own = terrain(x, z);
		CompletableFuture<?>[] all = new CompletableFuture<?>[parts.size() + 1];
		for (int i = 0; i < parts.size(); i++) {
			all[i] = parts.get(i);
		}
		all[parts.size()] = own;
		return CompletableFuture.allOf(all).thenApplyAsync(ignored -> {
			SeedChunk chunk = own.join();
			if (skip(x, z) || chunk == null) {
				return null;
			}
			int minY = this.heights.getMinY();
			int height = this.heights.getHeight();
			long[] open = new long[(height * 256 + 63) >> 6];
			LevelChunkSection[] sections = chunk.getSections();
			for (int i = 0; i < sections.length; i++) {
				LevelChunkSection section = sections[i];
				int base = i * 16;
				for (int y = 0; y < 16 && base + y < height; y++) {
					for (int bz = 0; bz < 16; bz++) {
						for (int bx = 0; bx < 16; bx++) {
							if (section.hasOnlyAir() || isOpen(section.getBlockState(bx, y, bz))) {
								int index = Expected.index(base + y, bz, bx);
								open[index >> 6] |= 1L << (index & 63);
							}
						}
					}
				}
			}
			for (CompletableFuture<Map<Long, Decorated>> part : parts) {
				Map<Long, Decorated> map = part.join();
				if (map == null) {
					return null;
				}
				Decorated decorated = map.get(key);
				if (decorated != null && decorated.carved() != null) {
					LongIterator iterator = decorated.carved().iterator();
					while (iterator.hasNext()) {
						long index = iterator.nextLong();
						open[(int) (index >> 6)] |= 1L << (index & 63);
					}
				}
			}
			int[] surface = new int[256];
			for (int bz = 0; bz < 16; bz++) {
				for (int bx = 0; bx < 16; bx++) {
					surface[bz << 4 | bx] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
				}
			}
			return new Expected(minY, height, open, surface);
		}, executor(distance(x, z)));
	}

	private CompletableFuture<Surface> startSurface(int x, int z) {
		long key = ChunkPos.asLong(x, z);
		List<CompletableFuture<Map<Long, Decorated>>> parts = new ArrayList<>(9);
		parts.add(decoration(x, z));
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx != 0 || dz != 0) {
					parts.add(decoration(x + dx, z + dz));
				}
			}
		}
		CompletableFuture<SeedChunk> own = terrain(x, z);
		CompletableFuture<?>[] all = new CompletableFuture<?>[parts.size() + 1];
		for (int i = 0; i < parts.size(); i++) {
			all[i] = parts.get(i);
		}
		all[parts.size()] = own;
		return CompletableFuture.allOf(all).thenApplyAsync(ignored -> {
			SeedChunk chunk = own.join();
			if (skip(x, z) || chunk == null) {
				return null;
			}
			Long2ObjectOpenHashMap<BlockState> overlay = new Long2ObjectOpenHashMap<>();
			for (CompletableFuture<Map<Long, Decorated>> part : parts) {
				Map<Long, Decorated> map = part.join();
				if (map == null) {
					return null;
				}
				Decorated decorated = map.get(key);
				if (decorated != null && decorated.changes() != null) {
					for (Long2ObjectMap.Entry<BlockState> entry : decorated.changes().long2ObjectEntrySet()) {
						overlay.putIfAbsent(entry.getLongKey(), entry.getValue());
					}
				}
			}
			int minY = this.heights.getMinY();
			int height = this.heights.getHeight();
			LevelChunkSection[] sections = chunk.getSections();
			int[] ground = new int[256];
			for (int bz = 0; bz < 16; bz++) {
				for (int bx = 0; bx < 16; bx++) {
					int top = minY;
					for (int dy = height - 1; dy >= 0; dy--) {
						LevelChunkSection section = sections[dy >> 4];
						if (section.hasOnlyAir()) {
							dy = (dy >> 4 << 4);
							continue;
						}
						BlockState state = section.getBlockState(bx, dy & 15, bz);
						if (!state.isAir() && state.getFluidState().isEmpty()) {
							top = minY + dy;
							break;
						}
					}
					ground[bz << 4 | bx] = top;
				}
			}
			return new Surface(chunk, overlay, minY, height, ground);
		}, executor(distance(x, z)));
	}

	private static boolean isOpen(BlockState state) {
		return state.isAir() || !state.getFluidState().isEmpty();
	}

	private CompletableFuture<Map<Long, Decorated>> decoration(int x, int z) {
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
				SeedChunk[] originals = new SeedChunk[parts.size()];
				SeedChunk[] chunks = new SeedChunk[parts.size()];
				for (int i = 0; i < chunks.length; i++) {
					SeedChunk chunk = parts.get(i).join();
					if (chunk == null) {
						return null;
					}
					originals[i] = chunk;
					chunks[i] = chunk.copy();
				}
				return guard(() -> decorate(new ChunkPos(x, z), originals, chunks));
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
				LOGGER.error("Frayd: " + this.label + " world generation failed", e);
				Minecraft.getInstance().execute(() -> ToggleNotifications.info(this.label + ": world generation failed, see the log."));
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

	private Map<Long, Decorated> decorate(ChunkPos center, SeedChunk[] originals, SeedChunk[] chunks) {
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
		Map<Long, Decorated> out = new HashMap<>();
		for (int i = 0; i < chunks.length; i++) {
			SeedChunk chunk = chunks[i];
			out.put(chunk.getPos().toLong(), new Decorated(PredictedOres.scan(chunk), this.openSpace ? carved(originals[i], chunk) : null,
					this.vegetation ? changes(originals[i], chunk) : null));
		}
		return out;
	}

	private LongOpenHashSet carved(SeedChunk before, SeedChunk after) {
		LongOpenHashSet carved = new LongOpenHashSet();
		LevelChunkSection[] old = before.getSections();
		LevelChunkSection[] now = after.getSections();
		int height = this.heights.getHeight();
		for (int i = 0; i < now.length; i++) {
			if (now[i].hasOnlyAir() && old[i].hasOnlyAir()) {
				continue;
			}
			int base = i * 16;
			for (int y = 0; y < 16 && base + y < height; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						if (isOpen(now[i].getBlockState(x, y, z)) && !isOpen(old[i].getBlockState(x, y, z))) {
							carved.add(Expected.index(base + y, z, x));
						}
					}
				}
			}
		}
		return carved;
	}

	private Long2ObjectOpenHashMap<BlockState> changes(SeedChunk before, SeedChunk after) {
		Long2ObjectOpenHashMap<BlockState> changes = new Long2ObjectOpenHashMap<>();
		LevelChunkSection[] old = before.getSections();
		LevelChunkSection[] now = after.getSections();
		int height = this.heights.getHeight();
		int first = Math.max(0, (SURFACE_FROM - this.heights.getMinY()) >> 4);
		for (int i = first; i < now.length; i++) {
			if (now[i].hasOnlyAir() && old[i].hasOnlyAir()) {
				continue;
			}
			int base = i * 16;
			for (int y = 0; y < 16 && base + y < height; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = now[i].getBlockState(x, y, z);
						if (state != old[i].getBlockState(x, y, z)) {
							changes.put(Expected.index(base + y, z, x), state);
						}
					}
				}
			}
		}
		return changes;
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

	private record Decorated(PredictedOres ores, LongOpenHashSet carved, Long2ObjectOpenHashMap<BlockState> changes) {
	}

	record Surface(SeedChunk terrain, Long2ObjectOpenHashMap<BlockState> overlay, int minY, int height, int[] ground) {
		BlockState state(int x, int y, int z) {
			int dy = y - this.minY;
			if (dy < 0 || dy >= this.height) {
				return Blocks.AIR.defaultBlockState();
			}
			BlockState changed = this.overlay.get(Expected.index(dy, z, x));
			return changed != null ? changed : this.terrain.getSections()[dy >> 4].getBlockState(x, dy & 15, z);
		}

		int ground(int z, int x) {
			return this.ground[z << 4 | x];
		}
	}

	record Expected(int minY, int height, long[] open, int[] surface) {
		static int index(int dy, int z, int x) {
			return dy << 8 | z << 4 | x;
		}

		boolean isOpen(int y, int z, int x) {
			int dy = y - this.minY;
			if (dy < 0 || dy >= this.height) {
				return true;
			}
			int index = index(dy, z, x);
			return (this.open[index >> 6] >>> (index & 63) & 1L) != 0;
		}

		int surface(int z, int x) {
			return this.surface[z << 4 | x];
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
