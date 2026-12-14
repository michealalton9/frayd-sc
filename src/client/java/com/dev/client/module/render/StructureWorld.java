package com.dev.client.module.render;

import com.dev.client.hook.Access;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

final class StructureWorld {
	private static final String SHIP = "ship";
	private static final ResourceKey<PlacedFeature> GATEWAY = ResourceKey.create(Registries.PLACED_FEATURE, Identifier.withDefaultNamespace("end_gateway_return"));
	private static final int GATEWAY_CHANCE = 700;
	private static final int GATEWAY_STEP = GenerationStep.Decoration.SURFACE_STRUCTURES.ordinal();

	private final StructureData data;
	private final long seed;
	private final ResourceKey<Level> dimension;
	private final LevelHeightAccessor heights;
	private final ChunkGenerator generator;
	private final RandomState randomState;
	private final ChunkGeneratorStructureState state;
	private final List<Holder<StructureSet>> sets;
	private final List<Set<StructureKind>> setKinds = new ArrayList<>();
	private final List<Map<Long, Optional<Found>>> starts = new ArrayList<>();
	private final Map<Holder<Biome>, Holder<Biome>> biomeRemap = new HashMap<>();
	private final Map<Long, Optional<Found>> gateways = new ConcurrentHashMap<>();
	private PlacedFeature gatewayFeature;
	private int gatewayIndex = -1;

	private StructureWorld(StructureData data, long seed, ResourceKey<Level> dimension, ResourceKey<LevelStem> stem, LevelHeightAccessor heights,
			StructureVersion version) {
		this.data = data;
		HolderLookup.RegistryLookup<Biome> biomes = data.access().lookupOrThrow(Registries.BIOME);
		version.biomeRemap().forEach((from, to) -> biomes.get(from).ifPresent(source -> biomes.get(to).ifPresent(target -> this.biomeRemap.put(source, target))));
		this.seed = seed;
		this.dimension = dimension;
		this.heights = heights;
		LevelStem level = data.dimensions().get(stem).orElseThrow();
		this.generator = level.generator();
		if (!(this.generator instanceof NoiseBasedChunkGenerator noise)) {
			throw new IllegalStateException("Not a noise generator: " + stem);
		}
		this.randomState = RandomState.create(noise.generatorSettings().value(), data.access().lookupOrThrow(Registries.NOISE), seed);
		this.state = this.generator.createState(data.access().lookupOrThrow(Registries.STRUCTURE_SET), this.randomState, seed);
		this.state.ensureStructuresGenerated();
		this.sets = this.state.possibleStructureSets();
		for (Holder<StructureSet> set : this.sets) {
			Set<StructureKind> kinds = new HashSet<>();
			for (StructureSet.StructureSelectionEntry entry : set.value().structures()) {
				StructureKind kind = kindOf(entry.structure());
				if (kind != null) {
					kinds.add(kind);
					if (kind.id().equals(StructureKind.END_CITY)) {
						kinds.add(StructureKind.of(StructureKind.END_CITY_SHIP));
					}
				}
			}
			this.setKinds.add(Set.copyOf(kinds));
			this.starts.add(new ConcurrentHashMap<>());
		}
		if (dimension == Level.END) {
			data.access().lookupOrThrow(Registries.PLACED_FEATURE).get(GATEWAY).ifPresent(placed -> {
				List<FeatureSorter.StepFeatureData> steps = Access.featuresPerStep(this.generator);
				if (GATEWAY_STEP < steps.size()) {
					int index = steps.get(GATEWAY_STEP).indexMapping().applyAsInt(placed.value());
					if (index >= 0) {
						this.gatewayFeature = placed.value();
						this.gatewayIndex = index;
					}
				}
			});
		}
	}

	private boolean gatewaysWanted(Set<StructureKind> wanted) {
		return this.gatewayIndex >= 0 && wanted.contains(StructureKind.of(StructureKind.END_GATEWAY));
	}

	private Found gatewayAt(WorldgenRandom random, int chunkX, int chunkZ) {
		long decoration = random.setDecorationSeed(this.seed, chunkX << 4, chunkZ << 4);
		random.setFeatureSeed(decoration, this.gatewayIndex, GATEWAY_STEP);
		if (random.nextFloat() >= 1.0F / GATEWAY_CHANCE) {
			return null;
		}
		long key = ChunkPos.asLong(chunkX, chunkZ);
		Optional<Found> cached = this.gateways.get(key);
		if (cached != null) {
			return cached.orElse(null);
		}
		Found found = placeGateway(random, chunkX, chunkZ);
		this.gateways.put(key, Optional.ofNullable(found));
		return found;
	}

	private Found placeGateway(WorldgenRandom random, int chunkX, int chunkZ) {
		int x = (chunkX << 4) + random.nextInt(16);
		int z = (chunkZ << 4) + random.nextInt(16);
		int ground = this.generator.getBaseHeight(x, z, Heightmap.Types.MOTION_BLOCKING, this.heights, this.randomState);
		if (ground <= this.heights.getMinY()) {
			return null;
		}
		int y = ground + Mth.randomBetweenInclusive(random, 3, 9);
		Holder<Biome> biome = this.generator.getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, this.randomState.sampler());
		if (!biome.value().getGenerationSettings().hasFeature(this.gatewayFeature)) {
			return null;
		}
		return new Found(StructureKind.of(StructureKind.END_GATEWAY), new BoundingBox(x - 1, y - 2, z - 1, x + 1, y + 2, z + 1),
				new ChunkPos(chunkX, chunkZ), this.dimension);
	}

	private static WorldgenRandom featureRandom() {
		return new WorldgenRandom(new XoroshiroRandomSource(0L));
	}

	private void gatewaysInArea(List<Found> found, int minX, int minZ, int maxX, int maxZ, BooleanSupplier cancelled) {
		WorldgenRandom random = featureRandom();
		for (int chunkX = minX; chunkX <= maxX; chunkX++) {
			if (cancelled.getAsBoolean()) {
				return;
			}
			for (int chunkZ = minZ; chunkZ <= maxZ; chunkZ++) {
				Found gateway = gatewayAt(random, chunkX, chunkZ);
				if (gateway != null) {
					found.add(gateway);
				}
			}
		}
	}

	private void nearestGateways(List<Found> best, int chunkX, int chunkZ, int radius, int count, Predicate<Found> skip, BooleanSupplier cancelled) {
		WorldgenRandom random = featureRandom();
		StructureKind kind = StructureKind.of(StructureKind.END_GATEWAY);
		for (int ring = 0; ring <= radius; ring++) {
			if (cancelled.getAsBoolean() || best.size() >= count && ring - 1 >= worst(best, chunkX, chunkZ)) {
				return;
			}
			for (int dx = -ring; dx <= ring; dx++) {
				int step = Math.abs(dx) == ring ? 1 : ring * 2;
				for (int dz = -ring; dz <= ring; dz += Math.max(1, step)) {
					consider(best, gatewayAt(random, chunkX + dx, chunkZ + dz), kind, skip, count, chunkX, chunkZ);
				}
			}
		}
	}

	static StructureWorld create(StructureData data, long seed, ResourceKey<Level> dimension, LevelHeightAccessor heights, StructureVersion version) {
		ResourceKey<LevelStem> stem = dimension == Level.OVERWORLD ? LevelStem.OVERWORLD
				: dimension == Level.NETHER ? LevelStem.NETHER
				: dimension == Level.END ? LevelStem.END : null;
		return stem == null ? null : new StructureWorld(data, seed, dimension, stem, heights, version);
	}

	long seed() {
		return this.seed;
	}

	ResourceKey<Level> dimension() {
		return this.dimension;
	}

	List<Found> inArea(Set<StructureKind> wanted, int minX, int minZ, int maxX, int maxZ, BooleanSupplier cancelled) {
		List<Found> found = new ArrayList<>();
		if (gatewaysWanted(wanted)) {
			gatewaysInArea(found, minX, minZ, maxX, maxZ, cancelled);
		}
		for (int set = 0; set < this.sets.size(); set++) {
			if (!overlaps(this.setKinds.get(set), wanted)) {
				continue;
			}
			for (ChunkPos pos : candidates(set, minX, minZ, maxX, maxZ)) {
				if (cancelled.getAsBoolean()) {
					return found;
				}
				Found start = startAt(set, pos.x, pos.z);
				if (start != null && wanted.contains(start.kind())) {
					found.add(start);
				}
			}
		}
		return found;
	}

	List<Found> nearest(StructureKind kind, int chunkX, int chunkZ, int radius, int count, Predicate<Found> skip, BooleanSupplier cancelled) {
		List<Found> best = new ArrayList<>();
		if (this.gatewayIndex >= 0 && kind.id().equals(StructureKind.END_GATEWAY)) {
			nearestGateways(best, chunkX, chunkZ, radius, count, skip, cancelled);
			return best;
		}
		for (int set = 0; set < this.sets.size(); set++) {
			if (!this.setKinds.get(set).contains(kind)) {
				continue;
			}
			StructurePlacement placement = this.sets.get(set).value().placement();
			if (!(placement instanceof RandomSpreadStructurePlacement spread) || spread.spacing() <= 0) {
				for (ChunkPos pos : sorted(candidates(set, chunkX - radius, chunkZ - radius, chunkX + radius, chunkZ + radius), chunkX, chunkZ)) {
					if (cancelled.getAsBoolean()) {
						return best;
					}
					if (best.size() >= count && chunkDistance(pos, chunkX, chunkZ) >= worst(best, chunkX, chunkZ)) {
						break;
					}
					consider(best, startAt(set, pos.x, pos.z), kind, skip, count, chunkX, chunkZ);
				}
				continue;
			}
			int spacing = spread.spacing();
			int regionX = Math.floorDiv(chunkX, spacing);
			int regionZ = Math.floorDiv(chunkZ, spacing);
			int rings = radius / spacing + 1;
			for (int ring = 0; ring <= rings; ring++) {
				if (best.size() >= count && (ring - 1) * spacing >= worst(best, chunkX, chunkZ)) {
					break;
				}
				List<ChunkPos> ringCandidates = new ArrayList<>();
				for (int dx = -ring; dx <= ring; dx++) {
					for (int dz = -ring; dz <= ring; dz++) {
						if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
							continue;
						}
						ChunkPos pos = spreadCandidate(spread, regionX + dx, regionZ + dz);
						if (pos != null && Math.abs(pos.x - chunkX) <= radius && Math.abs(pos.z - chunkZ) <= radius
								&& placement.isStructureChunk(this.state, pos.x, pos.z)) {
							ringCandidates.add(pos);
						}
					}
				}
				for (ChunkPos pos : sorted(ringCandidates, chunkX, chunkZ)) {
					if (cancelled.getAsBoolean()) {
						return best;
					}
					if (best.size() >= count && chunkDistance(pos, chunkX, chunkZ) >= worst(best, chunkX, chunkZ)) {
						break;
					}
					consider(best, startAt(set, pos.x, pos.z), kind, skip, count, chunkX, chunkZ);
				}
			}
		}
		return best;
	}

	private static void consider(List<Found> best, Found start, StructureKind kind, Predicate<Found> skip, int count, int chunkX, int chunkZ) {
		if (start == null || start.kind() != kind || skip.test(start)) {
			return;
		}
		best.add(start);
		best.sort(Comparator.comparingDouble(found -> chunkDistance(found.chunk(), chunkX, chunkZ)));
		while (best.size() > count) {
			best.removeLast();
		}
	}

	private static double worst(List<Found> best, int chunkX, int chunkZ) {
		return chunkDistance(best.getLast().chunk(), chunkX, chunkZ);
	}

	private List<ChunkPos> candidates(int set, int minX, int minZ, int maxX, int maxZ) {
		StructurePlacement placement = this.sets.get(set).value().placement();
		List<ChunkPos> result = new ArrayList<>();
		if (placement instanceof ConcentricRingsStructurePlacement rings) {
			List<ChunkPos> positions = this.state.getRingPositionsFor(rings);
			if (positions != null) {
				for (ChunkPos pos : positions) {
					if (pos.x >= minX && pos.x <= maxX && pos.z >= minZ && pos.z <= maxZ) {
						result.add(pos);
					}
				}
			}
			return result;
		}
		if (!(placement instanceof RandomSpreadStructurePlacement spread)) {
			return result;
		}
		int spacing = spread.spacing();
		for (int regionX = Math.floorDiv(minX, spacing); regionX <= Math.floorDiv(maxX, spacing); regionX++) {
			for (int regionZ = Math.floorDiv(minZ, spacing); regionZ <= Math.floorDiv(maxZ, spacing); regionZ++) {
				ChunkPos pos = spreadCandidate(spread, regionX, regionZ);
				if (pos != null && pos.x >= minX && pos.x <= maxX && pos.z >= minZ && pos.z <= maxZ
						&& placement.isStructureChunk(this.state, pos.x, pos.z)) {
					result.add(pos);
				}
			}
		}
		return result;
	}

	private ChunkPos spreadCandidate(RandomSpreadStructurePlacement spread, int regionX, int regionZ) {
		return spread.getPotentialStructureChunk(this.seed, regionX * spread.spacing(), regionZ * spread.spacing());
	}

	private Found startAt(int set, int chunkX, int chunkZ) {
		return this.starts.get(set).computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), key -> Optional.ofNullable(generateAt(set, chunkX, chunkZ)))
				.orElse(null);
	}

	private Found generateAt(int set, int chunkX, int chunkZ) {
		StructureSet structureSet = this.sets.get(set).value();
		if (!structureSet.placement().isStructureChunk(this.state, chunkX, chunkZ)) {
			return null;
		}
		ChunkPos pos = new ChunkPos(chunkX, chunkZ);
		List<StructureSet.StructureSelectionEntry> entries = structureSet.structures();
		if (entries.size() == 1) {
			return tryGenerate(entries.getFirst(), pos);
		}
		List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(entries);
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
		random.setLargeFeatureSeed(this.seed, chunkX, chunkZ);
		int total = 0;
		for (StructureSet.StructureSelectionEntry entry : left) {
			total += entry.weight();
		}
		while (!left.isEmpty()) {
			int roll = random.nextInt(total);
			int index = 0;
			for (StructureSet.StructureSelectionEntry entry : left) {
				roll -= entry.weight();
				if (roll < 0) {
					break;
				}
				index++;
			}
			StructureSet.StructureSelectionEntry entry = left.get(index);
			Found found = tryGenerate(entry, pos);
			if (found != null) {
				return found;
			}
			left.remove(index);
			total -= entry.weight();
		}
		return null;
	}

	private Found tryGenerate(StructureSet.StructureSelectionEntry entry, ChunkPos pos) {
		Holder<Structure> holder = entry.structure();
		Structure structure = holder.value();
		StructureStart start = structure.generate(holder, this.dimension, this.data.access(), this.generator, this.generator.getBiomeSource(),
				this.randomState, this.data.templates(), this.seed, pos, 0, this.heights,
				this.biomeRemap.isEmpty() ? structure.biomes()::contains : biome -> structure.biomes().contains(this.biomeRemap.getOrDefault(biome, biome)));
		if (!start.isValid()) {
			return null;
		}
		StructureKind kind = kindOf(holder);
		if (kind != null && kind.id().equals(StructureKind.END_CITY) && hasShip(start)) {
			kind = StructureKind.of(StructureKind.END_CITY_SHIP);
		}
		return kind == null ? null : new Found(kind, start.getBoundingBox(), pos, this.dimension);
	}

	private static boolean hasShip(StructureStart start) {
		for (StructurePiece piece : start.getPieces()) {
			if (piece instanceof TemplateStructurePiece template && SHIP.equals(Access.templateName(template))) {
				return true;
			}
		}
		return false;
	}

	ChunkGenerator generator() {
		return this.generator;
	}

	RandomState randomState() {
		return this.randomState;
	}

	Holder<Biome> shownBiome(Holder<Biome> biome) {
		return this.biomeRemap.getOrDefault(biome, biome);
	}

	Optional<ResourceKey<Biome>> predictedBiome(int quartX, int quartY, int quartZ) {
		return shownBiome(this.generator.getBiomeSource().getNoiseBiome(quartX, quartY, quartZ, this.randomState.sampler())).unwrapKey();
	}

	private static StructureKind kindOf(Holder<Structure> holder) {
		Optional<ResourceKey<Structure>> key = holder.unwrapKey();
		if (key.isEmpty()) {
			return null;
		}
		Identifier id = key.get().identifier();
		return StructureKind.of(id);
	}

	private static boolean overlaps(Set<StructureKind> a, Set<StructureKind> b) {
		for (StructureKind kind : a) {
			if (b.contains(kind)) {
				return true;
			}
		}
		return false;
	}

	private static List<ChunkPos> sorted(List<ChunkPos> positions, int chunkX, int chunkZ) {
		List<ChunkPos> copy = new ArrayList<>(positions);
		copy.sort(Comparator.comparingDouble(pos -> chunkDistance(pos, chunkX, chunkZ)));
		return copy;
	}

	private static double chunkDistance(ChunkPos pos, int chunkX, int chunkZ) {
		double dx = pos.x - chunkX;
		double dz = pos.z - chunkZ;
		return Math.sqrt(dx * dx + dz * dz);
	}

	record Found(StructureKind kind, BoundingBox box, ChunkPos chunk, ResourceKey<Level> dimension) {
		String key() {
			return this.dimension.identifier() + "|" + this.kind.id() + "|" + this.chunk.x + "," + this.chunk.z;
		}
	}
}
