package com.dev.client.module.render;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

final class SeedLevel implements WorldGenLevel {
	private static final Identifier REGION_RANDOM = Identifier.withDefaultNamespace("worldgen_region_random");
	private static final WorldBorder BORDER = new WorldBorder();
	private static final DifficultyInstance DIFFICULTY = new DifficultyInstance(Difficulty.NORMAL, 0L, 0L, 0.0F);

	private final SeedWorld world;
	private final ChunkPos center;
	private final SeedChunk[] chunks;
	private final BiomeManager biomeManager;
	private final RandomSource random;
	private final Map<BlockPos, BlockEntity> blockEntities = new HashMap<>();
	private long subTicks;

	SeedLevel(SeedWorld world, ChunkPos center, SeedChunk[] chunks) {
		this.world = world;
		this.center = center;
		this.chunks = chunks;
		this.biomeManager = new BiomeManager(this, world.zoomSeed());
		this.random = world.randomState().getOrCreateRandomFactory(REGION_RANDOM).at(center.getWorldPosition());
	}

	private SeedChunk chunk(int x, int z) {
		int dx = x - this.center.x;
		int dz = z - this.center.z;
		if (Math.abs(dx) > 1 || Math.abs(dz) > 1) {
			return null;
		}
		return this.chunks[(dx + 1) * 3 + dz + 1];
	}

	private SeedChunk chunkAt(BlockPos pos) {
		return chunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
	}

	@Override
	public long getSeed() {
		return this.world.seed();
	}

	@Override
	public boolean ensureCanWrite(BlockPos pos) {
		return chunkAt(pos) != null;
	}

	@Override
	public ServerLevel getLevel() {
		return null;
	}

	@Override
	public DifficultyInstance getCurrentDifficultyAt(BlockPos pos) {
		return DIFFICULTY;
	}

	@Override
	public long nextSubTickCount() {
		return this.subTicks++;
	}

	@Override
	public LevelData getLevelData() {
		return null;
	}

	@Override
	public MinecraftServer getServer() {
		return null;
	}

	@Override
	public ChunkSource getChunkSource() {
		return null;
	}

	@Override
	public RandomSource getRandom() {
		return this.random;
	}

	@Override
	public void playSound(Entity entity, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch) {
	}

	@Override
	public void addParticle(ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
	}

	@Override
	public void levelEvent(Entity entity, int type, BlockPos pos, int data) {
	}

	@Override
	public void gameEvent(Holder<GameEvent> event, Vec3 pos, GameEvent.Context context) {
	}

	@Override
	public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean require) {
		SeedChunk chunk = chunk(x, z);
		if (chunk == null && require) {
			throw new IllegalStateException("Requested chunk unavailable during world generation");
		}
		return chunk;
	}

	@Override
	public boolean hasChunk(int x, int z) {
		return chunk(x, z) != null;
	}

	@Override
	public int getHeight(Heightmap.Types type, int x, int z) {
		SeedChunk chunk = chunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
		return chunk == null ? getMinY() : chunk.getHeight(type, x & 15, z & 15) + 1;
	}

	@Override
	public int getSkyDarken() {
		return 0;
	}

	@Override
	public BiomeManager getBiomeManager() {
		return this.biomeManager;
	}

	@Override
	public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
		return this.world.biomeAt(x, y, z);
	}

	@Override
	public boolean isClientSide() {
		return false;
	}

	@Override
	public int getSeaLevel() {
		return this.world.generator().getSeaLevel();
	}

	@Override
	public DimensionType dimensionType() {
		return this.world.dimensionType();
	}

	@Override
	public RegistryAccess registryAccess() {
		return this.world.registryAccess();
	}

	@Override
	public FeatureFlagSet enabledFeatures() {
		return FeatureFlags.VANILLA_SET;
	}

	@Override
	public EnvironmentAttributeReader environmentAttributes() {
		return EnvironmentAttributeReader.EMPTY;
	}

	@Override
	public LevelTickAccess<Block> getBlockTicks() {
		return BlackholeTickAccess.emptyLevelList();
	}

	@Override
	public LevelTickAccess<Fluid> getFluidTicks() {
		return BlackholeTickAccess.emptyLevelList();
	}

	@Override
	public List<Entity> getEntities(Entity except, AABB box, Predicate<? super Entity> predicate) {
		return List.of();
	}

	@Override
	public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> test, AABB box, Predicate<? super T> predicate) {
		return List.of();
	}

	@Override
	public List<? extends Player> players() {
		return List.of();
	}

	@Override
	public float getShade(Direction direction, boolean shade) {
		return 1.0F;
	}

	@Override
	public LevelLightEngine getLightEngine() {
		return null;
	}

	@Override
	public WorldBorder getWorldBorder() {
		return BORDER;
	}

	@Override
	public boolean isStateAtPosition(BlockPos pos, Predicate<BlockState> predicate) {
		return predicate.test(getBlockState(pos));
	}

	@Override
	public boolean isFluidAtPosition(BlockPos pos, Predicate<FluidState> predicate) {
		return predicate.test(getFluidState(pos));
	}

	@Override
	public boolean setBlock(BlockPos pos, BlockState state, int flags, int recursionLeft) {
		SeedChunk chunk = chunkAt(pos);
		if (chunk == null) {
			return false;
		}
		chunk.setBlockState(pos, state, flags);
		BlockPos key = pos.immutable();
		if (state.hasBlockEntity() && state.getBlock() instanceof EntityBlock block) {
			BlockEntity entity = block.newBlockEntity(key, state);
			if (entity != null) {
				this.blockEntities.put(key, entity);
			} else {
				this.blockEntities.remove(key);
			}
		} else {
			this.blockEntities.remove(key);
		}
		return true;
	}

	@Override
	public boolean removeBlock(BlockPos pos, boolean isMoving) {
		return setBlock(pos, getFluidState(pos).createLegacyBlock(), 3, 512);
	}

	@Override
	public boolean destroyBlock(BlockPos pos, boolean drop, Entity entity, int recursionLeft) {
		if (getBlockState(pos).isAir()) {
			return false;
		}
		return setBlock(pos, getFluidState(pos).createLegacyBlock(), 3, recursionLeft);
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return this.blockEntities.get(pos);
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		SeedChunk chunk = chunkAt(pos);
		return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		SeedChunk chunk = chunkAt(pos);
		return chunk == null ? Fluids.EMPTY.defaultFluidState() : chunk.getFluidState(pos);
	}

	@Override
	public int getHeight() {
		return this.world.heights().getHeight();
	}

	@Override
	public int getMinY() {
		return this.world.heights().getMinY();
	}
}
