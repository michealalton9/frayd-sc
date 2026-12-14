package com.dev.client.module.render;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

final class BaseScanner {
	private static final long BUDGET_NANOS = 3_000_000L;
	private static final int SHAFT_MIN = 10;
	private static final int TUNNEL_MIN = 12;
	private static final int SHAFT_BELOW_SURFACE = 6;
	private static long sharedDeadline;
	private static final int NATURAL_KELP_LENGTH = 10;
	private static final int NATURAL_KELP_MIN_AGE = 20;
	private static final int NATURAL_KELP_MAX_AGE = 23;
	private static final int LAVA_LEVEL = -50;
	private static final Set<ResourceKey<Biome>> BAMBOO_HOME = Set.of(Biomes.JUNGLE, Biomes.BAMBOO_JUNGLE);
	private static final Set<ResourceKey<Biome>> BERRY_HOME = Set.of(Biomes.TAIGA, Biomes.SNOWY_TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA,
			Biomes.OLD_GROWTH_SPRUCE_TAIGA);
	private static final Set<ResourceKey<Biome>> VINE_HOME = Set.of(Biomes.LUSH_CAVES);
	private static final Set<ResourceKey<Biome>> DRIPSTONE_HOME = Set.of(Biomes.DRIPSTONE_CAVES);
	private final Long2ObjectOpenHashMap<Holder<Biome>> biomeCache = new Long2ObjectOpenHashMap<>();
	private static final Set<ResourceKey<Biome>> BEE_BIOMES = Set.of(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.FOREST, Biomes.FLOWER_FOREST,
			Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.MEADOW, Biomes.CHERRY_GROVE, Biomes.MANGROVE_SWAMP);
	private static final Set<Block> CAST_BLOCKS = Set.of(Blocks.COBBLESTONE, Blocks.OBSIDIAN, Blocks.BASALT, Blocks.COBBLED_DEEPSLATE);
	private static final Set<Block> EXTRA = Set.of(Blocks.KELP, Blocks.SMALL_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD, Blocks.LARGE_AMETHYST_BUD,
			Blocks.AMETHYST_CLUSTER, Blocks.SPAWNER, Blocks.BEE_NEST, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.COBBLESTONE, Blocks.OBSIDIAN,
			Blocks.BASALT, Blocks.COBBLED_DEEPSLATE);

	private final Long2ObjectOpenHashMap<Report> reports = new Long2ObjectOpenHashMap<>();
	private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();
	private final Long2LongOpenHashMap dirty = new Long2LongOpenHashMap();
	private ClientLevel level;

	void reset() {
		this.reports.clear();
		this.pending.clear();
		this.dirty.clear();
		this.level = null;
	}

	ClientLevel level() {
		return this.level;
	}

	Report report(long key) {
		return this.reports.get(key);
	}

	Long2ObjectOpenHashMap<Report> reports() {
		return this.reports;
	}

	static void newTick() {
		sharedDeadline = System.nanoTime() + BUDGET_NANOS;
	}

	void tick(ClientLevel level, Vec3 player, int renderDistance, Options options, Consumer<Report> scanned) {
		if (level != this.level) {
			this.reports.clear();
			this.pending.clear();
			this.dirty.clear();
			this.level = level;
			queueAround(player, renderDistance);
		}
		long now = System.currentTimeMillis();
		ObjectIterator<Long2LongMap.Entry> iterator = this.dirty.long2LongEntrySet().fastIterator();
		while (iterator.hasNext()) {
			Long2LongMap.Entry entry = iterator.next();
			if (now >= entry.getLongValue()) {
				this.pending.add(entry.getLongKey());
				iterator.remove();
			}
		}
		long deadline = sharedDeadline != 0L ? sharedDeadline : System.nanoTime() + BUDGET_NANOS;
		while (!this.pending.isEmpty() && System.nanoTime() < deadline) {
			long key = this.pending.removeFirstLong();
			Report report = scan(key, options);
			if (report == null) {
				this.reports.remove(key);
			} else {
				this.reports.put(key, report);
				scanned.accept(report);
			}
		}
	}

	void requeueAll(Vec3 player, int renderDistance) {
		this.pending.clear();
		queueAround(player, renderDistance);
	}

	void onChunkLoad(ClientLevel level, LevelChunk chunk) {
		if (level == this.level) {
			this.pending.add(chunk.getPos().toLong());
		}
	}

	void onChunkUnload(ClientLevel level, LevelChunk chunk) {
		if (level == this.level) {
			long key = chunk.getPos().toLong();
			this.reports.remove(key);
			this.pending.remove(key);
			this.dirty.remove(key);
		}
	}

	void markDirty(ClientLevel level, int chunkX, int chunkZ, long delayMillis) {
		if (level != this.level) {
			return;
		}
		long key = ChunkPos.asLong(chunkX, chunkZ);
		if (!this.pending.contains(key) && !this.dirty.containsKey(key)) {
			this.dirty.put(key, System.currentTimeMillis() + delayMillis);
		}
	}

	private void queueAround(Vec3 player, int renderDistance) {
		int centerX = SectionPos.blockToSectionCoord(player.x);
		int centerZ = SectionPos.blockToSectionCoord(player.z);
		LongArrayList keys = new LongArrayList();
		for (int x = centerX - renderDistance; x <= centerX + renderDistance; x++) {
			for (int z = centerZ - renderDistance; z <= centerZ + renderDistance; z++) {
				keys.add(ChunkPos.asLong(x, z));
			}
		}
		long[] sorted = keys.toLongArray();
		LongArrays.quickSort(sorted, (a, b) -> Long.compare(distanceSqr(a, centerX, centerZ), distanceSqr(b, centerX, centerZ)));
		for (long key : sorted) {
			this.pending.add(key);
		}
	}

	private static long distanceSqr(long key, int centerX, int centerZ) {
		long dx = ChunkPos.getX(key) - centerX;
		long dz = ChunkPos.getZ(key) - centerZ;
		return dx * dx + dz * dz;
	}

	private static boolean interesting(BlockState state) {
		Block block = state.getBlock();
		if (BaseSignals.tracked(block) || EXTRA.contains(block) || BaseSignals.wood(block) || BaseSignals.builtDeepslate(block)) {
			return true;
		}
		if (placedLeaves(state)) {
			return true;
		}
		if (block == Blocks.DEEPSLATE) {
			return state.getValue(BlockStateProperties.AXIS) != Direction.Axis.Y;
		}
		return !state.getFluidState().isEmpty() && !state.getFluidState().isSource();
	}

	private static boolean plant(BlockState state) {
		return state.is(Blocks.BAMBOO) || state.is(Blocks.BAMBOO_SAPLING) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.CAVE_VINES)
				|| state.is(Blocks.CAVE_VINES_PLANT) || state.is(Blocks.POINTED_DRIPSTONE);
	}

	private static boolean decaying(BlockState state) {
		return state.getBlock() instanceof LeavesBlock && state.hasProperty(BlockStateProperties.PERSISTENT)
				&& !state.getValue(BlockStateProperties.PERSISTENT) && state.getValue(BlockStateProperties.DISTANCE) >= LeavesBlock.DECAY_DISTANCE;
	}

	private static boolean placedLeaves(BlockState state) {
		return state.getBlock() instanceof LeavesBlock && state.hasProperty(BlockStateProperties.PERSISTENT)
				&& state.getValue(BlockStateProperties.PERSISTENT);
	}

	boolean pendingEmpty() {
		return this.pending.isEmpty() && this.dirty.isEmpty();
	}

	private static boolean fake(BlockState state) {
		return state.is(Blocks.DEEPSLATE) || state.is(Blocks.BEDROCK);
	}

	private Report scan(long key, Options options) {
		int chunkX = ChunkPos.getX(key);
		int chunkZ = ChunkPos.getZ(key);
		LevelChunk chunk = this.level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
		if (chunk == null) {
			return null;
		}
		ResourceKey<Level> dimension = this.level.dimension();
		Report report = new Report(key, chunkX, chunkZ, dimension);
		report.surfaceY = surface(chunk);
		LevelChunkSection[] sections = chunk.getSections();
		int baseX = SectionPos.sectionToBlockCoord(chunkX);
		int baseZ = SectionPos.sectionToBlockCoord(chunkZ);
		int seaLevel = this.level.getSeaLevel();
		boolean overworld = dimension == Level.OVERWORLD;
		boolean nether = dimension == Level.NETHER;
		List<Integer> fakeSections = new ArrayList<>();
		boolean plants = options.plants();
		boolean decay = options.decay();
		this.biomeCache.clear();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			if (section.hasOnlyAir()) {
				continue;
			}
			int baseY = SectionPos.sectionToBlockCoord(this.level.getMinSectionY() + index);
			if (section.maybeHas(BaseScanner::fake) && !section.maybeHas(state -> !fake(state))) {
				fakeSections.add(index);
				report.hiddenTop = Math.max(report.hiddenTop, baseY + 16);
				continue;
			}
			if (!section.maybeHas(state -> interesting(state) || plants && plant(state) || decay && decaying(state))) {
				continue;
			}
			for (int y = 0; y < 16; y++) {
				int worldY = baseY + y;
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						if (decay && decaying(state)) {
							report.decayingLeaves++;
							continue;
						}
						if (plants && plant(state)) {
							pos.set(baseX + x, worldY, baseZ + z);
							plant(report, state, pos, overworld);
							continue;
						}
						if (!interesting(state)) {
							continue;
						}
						Block block = state.getBlock();
						pos.set(baseX + x, worldY, baseZ + z);
						count(report, state, block, pos, worldY, seaLevel, overworld, nether);
					}
				}
			}
		}
		report.hidden = fakeSections.size() >= 2;
		if (report.hidden && options.lightLeaks()) {
			lightLeaks(report, chunkX, chunkZ, fakeSections);
		}
		for (BlockEntity entity : chunk.getBlockEntities().values()) {
			int sectionIndex = this.level.getSectionIndex(entity.getBlockPos().getY());
			if (report.hidden && fakeSections.contains(sectionIndex)) {
				report.hiddenBlockEntities++;
				report.ySum += entity.getBlockPos().getY();
				report.yCount++;
				continue;
			}
			if (entity instanceof SpawnerBlockEntity spawner) {
				spawner(report, spawner, overworld, nether);
			}
		}
		if (options.geometry()) {
			geometry(report, chunk, sections, overworld);
		}
		entities(report, baseX, baseZ);
		report.signatures = BaseSignals.signatures(report.counts, report.extra);
		return report;
	}

	private void count(Report report, BlockState state, Block block, BlockPos pos, int worldY, int seaLevel, boolean overworld, boolean nether) {
		BaseSignals.Signal signal = BaseSignals.signal(block);
		if (signal != null || BaseSignals.Structure.SIGNATURE_BLOCKS.contains(block)) {
			report.counts.addTo(block, 1);
			if (signal != null && signal.weight() > 0.0F) {
				report.ySum += worldY;
				report.yCount++;
				if (worldY < 0) {
					report.deepCounts.addTo(block, 1);
				}
			}
			if (block == Blocks.CHEST && state.getValue(BlockStateProperties.WATERLOGGED)) {
				report.extra.addTo("waterlogged_chests", 1);
			}
		}
		if (BaseSignals.wood(block)) {
			report.extra.addTo("wood", 1);
		}
		if (BaseSignals.builtDeepslate(block)) {
			report.builtDeepslate++;
			report.weakSum += worldY;
			report.weakCount++;
		}
		if (placedLeaves(state)) {
			report.placedLeaves++;
			report.weakSum += worldY;
			report.weakCount++;
			return;
		}
		if (block == Blocks.DEEPSLATE) {
			report.rotatedDeepslate++;
			report.ySum += worldY;
			report.yCount++;
			return;
		}
		if (block == Blocks.KELP) {
			kelp(report, state, pos);
			report.weakSum += worldY;
			report.weakCount++;
			return;
		}
		if (block == Blocks.AMETHYST_CLUSTER) {
			report.clusters++;
			report.buds++;
			report.weakSum += worldY;
			report.weakCount++;
			return;
		}
		if (block == Blocks.SMALL_AMETHYST_BUD || block == Blocks.MEDIUM_AMETHYST_BUD || block == Blocks.LARGE_AMETHYST_BUD) {
			report.buds++;
			report.weakSum += worldY;
			report.weakCount++;
			return;
		}
		if (block == Blocks.SPAWNER) {
			report.extra.addTo("spawners", 1);
			return;
		}
		if (block == Blocks.BEE_NEST) {
			if (!naturalBeeNest(pos, overworld)) {
				report.oddBeeNests++;
				report.ySum += worldY;
				report.yCount++;
			}
			return;
		}
		if (block == Blocks.FIRE || block == Blocks.SOUL_FIRE) {
			if (!nether) {
				report.fire++;
			}
			return;
		}
		if (CAST_BLOCKS.contains(block)) {
			if (overworld && worldY >= seaLevel) {
				report.castBlocks++;
			}
			return;
		}
		if (!state.getFluidState().isEmpty() && !state.getFluidState().isSource() && overworld && worldY >= seaLevel - 2) {
			report.flowingFluid++;
			if (state.getFluidState().is(FluidTags.LAVA)) {
				report.flowingLava++;
			}
		}
	}

	private int surface(LevelChunk chunk) {
		long total = 0;
		int count = 0;
		for (int x = 2; x < 16; x += 4) {
			for (int z = 2; z < 16; z += 4) {
				int height = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
				if (height > this.level.getMinY()) {
					total += height + 1;
					count++;
				}
			}
		}
		return count == 0 ? this.level.getSeaLevel() : (int) (total / count);
	}

	private void kelp(Report report, BlockState state, BlockPos top) {
		int length = 1;
		BlockPos.MutableBlockPos below = top.mutable();
		while (length < 64) {
			below.move(Direction.DOWN);
			if (!this.level.getBlockState(below).is(Blocks.KELP_PLANT)) {
				break;
			}
			length++;
		}
		int age = state.getValue(GrowingPlantHeadBlock.AGE);
		if (age < NATURAL_KELP_MIN_AGE) {
			report.kelpPlaced++;
		} else if (length > NATURAL_KELP_LENGTH || age > NATURAL_KELP_MAX_AGE) {
			report.kelpGrown++;
		} else {
			report.kelpNatural++;
		}
	}

	private void plant(Report report, BlockState state, BlockPos pos, boolean overworld) {
		Plant kind;
		Set<ResourceKey<Biome>> home;
		if (state.is(Blocks.BAMBOO) || state.is(Blocks.BAMBOO_SAPLING)) {
			if (this.level.getBlockState(pos.below()).is(Blocks.BAMBOO)) {
				return;
			}
			kind = Plant.BAMBOO;
			home = BAMBOO_HOME;
		} else if (state.is(Blocks.SWEET_BERRY_BUSH)) {
			kind = Plant.BERRIES;
			home = BERRY_HOME;
		} else if (state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)) {
			BlockState above = this.level.getBlockState(pos.above());
			if (above.is(Blocks.CAVE_VINES) || above.is(Blocks.CAVE_VINES_PLANT)) {
				return;
			}
			kind = Plant.VINES;
			home = VINE_HOME;
		} else {
			Direction tip = state.getValue(BlockStateProperties.VERTICAL_DIRECTION);
			if (this.level.getBlockState(pos.relative(tip.getOpposite())).is(Blocks.POINTED_DRIPSTONE)) {
				return;
			}
			kind = Plant.DRIPSTONE;
			home = DRIPSTONE_HOME;
		}
		if (overworld && nearHome(pos, home)) {
			return;
		}
		report.oddPlants[kind.ordinal()]++;
		report.weakSum += pos.getY();
		report.weakCount++;
	}

	private boolean nearHome(BlockPos pos, Set<ResourceKey<Biome>> home) {
		int qx = QuartPos.fromBlock(pos.getX());
		int qy = QuartPos.fromBlock(pos.getY());
		int qz = QuartPos.fromBlock(pos.getZ());
		if (inHome(qx, qy, qz, home)) {
			return true;
		}
		for (Direction direction : Direction.values()) {
			if (inHome(qx + direction.getStepX(), qy + direction.getStepY(), qz + direction.getStepZ(), home)) {
				return true;
			}
		}
		return false;
	}

	private boolean inHome(int qx, int qy, int qz, Set<ResourceKey<Biome>> home) {
		long key = BlockPos.asLong(qx, qy, qz);
		Holder<Biome> biome = this.biomeCache.get(key);
		if (biome == null) {
			biome = this.level.getNoiseBiome(qx, qy, qz);
			this.biomeCache.put(key, biome);
		}
		return biome.is(home::contains);
	}

	private boolean naturalBeeNest(BlockPos pos, boolean overworld) {
		if (!overworld || !this.level.getBiome(pos).is(BEE_BIOMES::contains)) {
			return false;
		}
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockState next = this.level.getBlockState(pos.relative(direction));
			if (BaseSignals.path(next.getBlock()).endsWith("_log")) {
				return true;
			}
		}
		return false;
	}

	private void spawner(Report report, SpawnerBlockEntity spawner, boolean overworld, boolean nether) {
		BlockPos pos = spawner.getBlockPos();
		Entity display = spawner.getSpawner().getOrCreateDisplayEntity(this.level, pos);
		EntityType<?> type = display == null ? null : display.getType();
		String mob = type == null ? "empty" : EntityType.getKey(type).getPath();
		report.extra.addTo("spawner:" + mob, 1);
		String reason = null;
		if (type == null) {
			reason = "empty";
		} else if (this.level.canSeeSky(pos.above())) {
			reason = "open sky";
		} else if (overworld && (type == EntityType.ZOMBIE || type == EntityType.SKELETON || type == EntityType.SPIDER)) {
			if (!near(pos, 4, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE)) {
				reason = "no dungeon around it";
			}
		} else if (overworld && type == EntityType.CAVE_SPIDER) {
			if (!near(pos, 6, Blocks.COBWEB, Blocks.RAIL, Blocks.OAK_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.OAK_FENCE, Blocks.DARK_OAK_FENCE)) {
				reason = "no mineshaft around it";
			}
		} else if (overworld && type == EntityType.SILVERFISH) {
			if (!near(pos, 5, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS)) {
				reason = "no stronghold around it";
			}
		} else if (nether && type == EntityType.BLAZE) {
			if (!near(pos, 4, Blocks.NETHER_BRICKS)) {
				reason = "no fortress around it";
			}
		} else if (nether && type == EntityType.MAGMA_CUBE) {
			if (!near(pos, 6, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.GILDED_BLACKSTONE)) {
				reason = "no bastion around it";
			}
		} else {
			reason = "never generates there";
		}
		if (reason != null) {
			report.oddSpawners.add(mob.replace('_', ' ') + ", " + reason);
			report.ySum += pos.getY();
			report.yCount++;
		}
	}

	private boolean near(BlockPos center, int radius, Block... blocks) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dy = -radius; dy <= radius; dy++) {
				for (int dz = -radius; dz <= radius; dz++) {
					pos.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
					BlockState state = this.level.getBlockState(pos);
					for (Block block : blocks) {
						if (state.is(block)) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	private void lightLeaks(Report report, int chunkX, int chunkZ, List<Integer> fakeSections) {
		LayerLightEventListener light = this.level.getLightEngine().getLayerListener(LightLayer.BLOCK);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int index : fakeSections) {
			int sectionY = this.level.getMinSectionY() + index;
			DataLayer data = light.getDataLayerData(SectionPos.of(chunkX, sectionY, chunkZ));
			if (data == null || data.isEmpty()) {
				continue;
			}
			int baseY = SectionPos.sectionToBlockCoord(sectionY);
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						int value = data.get(x, y, z);
						if (value < 14) {
							continue;
						}
						pos.set(SectionPos.sectionToBlockCoord(chunkX) + x, baseY + y, SectionPos.sectionToBlockCoord(chunkZ) + z);
						if (!peak(light, data, pos, x, y, z, value)) {
							continue;
						}
						if (value == 14) {
							report.torchLeaks++;
						} else if (pos.getY() > LAVA_LEVEL) {
							report.brightLeaks++;
						}
						report.ySum += pos.getY();
						report.yCount++;
					}
				}
			}
		}
	}

	private static boolean peak(LayerLightEventListener light, DataLayer data, BlockPos pos, int x, int y, int z, int value) {
		for (Direction direction : Direction.values()) {
			int nx = x + direction.getStepX();
			int ny = y + direction.getStepY();
			int nz = z + direction.getStepZ();
			int next = nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && nz >= 0 && nz < 16 ? data.get(nx, ny, nz)
					: light.getLightValue(pos.relative(direction));
			if (next >= value) {
				return false;
			}
		}
		return true;
	}

	private void geometry(Report report, LevelChunk chunk, LevelChunkSection[] sections, boolean overworld) {
		int minY = this.level.getMinY();
		int[] tops = new int[256];
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				tops[x * 16 + z] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - SHAFT_BELOW_SURFACE;
			}
		}
		for (int x = 1; x < 15; x++) {
			for (int z = 1; z < 15; z++) {
				int run = 0;
				int top = tops[x * 16 + z];
				for (int y = minY + 1; y <= top; y++) {
					if (y < top && shaftCell(sections, minY, x, y, z)) {
						run++;
						continue;
					}
					if (run >= SHAFT_MIN) {
						report.shafts++;
						report.geometrySum += y - run / 2;
						report.geometryCount++;
					}
					run = 0;
				}
			}
		}
		int lowestTop = Integer.MAX_VALUE;
		for (int top : tops) {
			lowestTop = Math.min(lowestTop, top);
		}
		for (int y = minY + 1; y < lowestTop - 2; y++) {
			for (int line = 1; line < 15; line++) {
				int alongX = 0;
				int alongZ = 0;
				for (int i = 0; i <= 16; i++) {
					boolean inX = i < 16 && tunnelCell(sections, minY, i, y, line, true);
					boolean inZ = i < 16 && tunnelCell(sections, minY, line, y, i, false);
					alongX = countTunnel(report, inX, alongX, y);
					alongZ = countTunnel(report, inZ, alongZ, y);
				}
			}
		}
		if (overworld) {
			LevelChunkSection bottom = sections[0];
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					if (bottom.getBlockState(x, 0, z).isAir() && !bottom.hasOnlyAir()) {
						report.bedrockHoles++;
					}
				}
			}
			if (report.bedrockHoles > 0) {
				report.geometrySum += minY;
				report.geometryCount++;
			}
		}
	}

	private static int countTunnel(Report report, boolean cell, int run, int y) {
		if (cell) {
			return run + 1;
		}
		if (run >= TUNNEL_MIN) {
			report.tunnels++;
			report.geometrySum += y;
			report.geometryCount++;
		}
		return 0;
	}

	private static BlockState at(LevelChunkSection[] sections, int minY, int x, int y, int z) {
		int index = y - minY >> 4;
		if (index < 0 || index >= sections.length) {
			return Blocks.AIR.defaultBlockState();
		}
		return sections[index].getBlockState(x, y - minY & 15, z);
	}

	private static boolean open(BlockState state) {
		return state.isAir() || state.is(Blocks.LADDER);
	}

	private static boolean solid(BlockState state) {
		return !state.isAir() && state.getFluidState().isEmpty();
	}

	private static boolean shaftCell(LevelChunkSection[] sections, int minY, int x, int y, int z) {
		return open(at(sections, minY, x, y, z)) && solid(at(sections, minY, x + 1, y, z)) && solid(at(sections, minY, x - 1, y, z))
				&& solid(at(sections, minY, x, y, z + 1)) && solid(at(sections, minY, x, y, z - 1));
	}

	private static boolean tunnelCell(LevelChunkSection[] sections, int minY, int x, int y, int z, boolean alongX) {
		if (!open(at(sections, minY, x, y, z)) || !open(at(sections, minY, x, y + 1, z)) || !solid(at(sections, minY, x, y - 1, z))
				|| !solid(at(sections, minY, x, y + 2, z))) {
			return false;
		}
		int sx = alongX ? 0 : 1;
		int sz = alongX ? 1 : 0;
		return solid(at(sections, minY, x + sx, y, z + sz)) && solid(at(sections, minY, x - sx, y, z - sz))
				&& solid(at(sections, minY, x + sx, y + 1, z + sz)) && solid(at(sections, minY, x - sx, y + 1, z - sz));
	}

	private void entities(Report report, int baseX, int baseZ) {
		AABB area = new AABB(baseX, this.level.getMinY(), baseZ, baseX + 16, this.level.getMaxY() + 1, baseZ + 16);
		Object2IntOpenHashMap<EntityType<?>> animals = new Object2IntOpenHashMap<>();
		for (Entity entity : this.level.getEntities((Entity) null, area, entity -> !(entity instanceof Player))) {
			EntityType<?> type = entity.getType();
			boolean counted = true;
			if (type == EntityType.ITEM_FRAME || type == EntityType.GLOW_ITEM_FRAME || type == EntityType.ARMOR_STAND || type == EntityType.PAINTING) {
				report.decorEntities++;
			} else if (type == EntityType.CHEST_MINECART || type == EntityType.HOPPER_MINECART || type == EntityType.FURNACE_MINECART
					|| type == EntityType.TNT_MINECART) {
				report.carts++;
			} else if (type == EntityType.LEASH_KNOT || type == EntityType.END_CRYSTAL) {
				report.decorEntities++;
			} else if (entity instanceof TamableAnimal tamable && tamable.isTame()) {
				report.pets++;
			} else if (type == EntityType.VILLAGER) {
				report.villagers++;
			} else if (entity instanceof Animal) {
				animals.addTo(type, 1);
				counted = false;
			} else {
				counted = false;
			}
			if (counted) {
				report.ySum += (long) entity.getY();
				report.yCount++;
				if (report.hiddenTop != Integer.MIN_VALUE && entity.getY() < report.hiddenTop) {
					report.entitiesUnderFake++;
				}
			}
		}
		for (int count : animals.values()) {
			report.farmAnimals = Math.max(report.farmAnimals, count);
		}
	}

	record Options(boolean lightLeaks, boolean geometry, boolean plants, boolean decay) {
	}

	enum Plant {
		BAMBOO("bamboo stalk", "bamboo stalks", "outside a jungle"),
		BERRIES("berry bush", "berry bushes", "outside a taiga"),
		VINES("cave vine", "cave vines", "outside lush caves"),
		DRIPSTONE("dripstone spike", "dripstone spikes", "outside dripstone caves");

		final String one;
		final String many;
		final String where;

		Plant(String one, String many, String where) {
			this.one = one;
			this.many = many;
			this.where = where;
		}
	}

	static final class Report {
		final long key;
		final int chunkX;
		final int chunkZ;
		final ResourceKey<Level> dimension;
		final Object2IntOpenHashMap<Block> counts = new Object2IntOpenHashMap<>();
		final Object2IntOpenHashMap<String> extra = new Object2IntOpenHashMap<>();
		final List<String> oddSpawners = new ArrayList<>();
		final Object2IntOpenHashMap<Block> deepCounts = new Object2IntOpenHashMap<>();
		int builtDeepslate;
		int placedLeaves;
		int hiddenBlockEntities;
		int shafts;
		int tunnels;
		int bedrockHoles;
		int geometrySum;
		int geometryCount;
		int rotatedDeepslate;
		int kelpGrown;
		int kelpPlaced;
		int kelpNatural;
		int decayingLeaves;
		int buds;
		int clusters;
		final int[] oddPlants = new int[Plant.values().length];
		int oddBeeNests;
		int fire;
		int castBlocks;
		int flowingFluid;
		int flowingLava;
		int decorEntities;
		int carts;
		int pets;
		int villagers;
		int farmAnimals;
		int entitiesUnderFake;
		int torchLeaks;
		int brightLeaks;
		boolean hidden;
		int hiddenTop = Integer.MIN_VALUE;
		Set<BaseSignals.Structure> signatures = Set.of();
		long ySum;
		int yCount;
		long weakSum;
		int weakCount;
		int surfaceY;

		Report(long key, int chunkX, int chunkZ, ResourceKey<Level> dimension) {
			this.key = key;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.dimension = dimension;
		}

		int geometryY() {
			return this.geometryCount > 0 ? this.geometrySum / this.geometryCount : evidenceY();
		}

		int evidenceY() {
			if (this.yCount > 0) {
				return (int) (this.ySum / this.yCount);
			}
			return this.weakCount > 0 ? (int) (this.weakSum / this.weakCount) : this.surfaceY;
		}
	}
}
