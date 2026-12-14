package com.dev.client.module.movement;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class PathWorld {
	static final double SPRINT = 3.564;
	static final double DIAGONAL = SPRINT * Math.sqrt(2.0);
	static final double JUMP = 2.0;
	static final double FALL = 1.0;
	static final double VERTICAL = 1.0;
	static final double WATER = 9.0;
	static final double BRIDGE = 12.0;
	static final double PILLAR = 12.0;
	static final double WIND_JUMP = 18.0;
	static final double INFINITE = 1.0E9;
	private static final double BREAK_EXTRA = 4.0;
	private static final double FALLING_ABOVE = 30.0;
	private static final double LAVA_NEAR = 40.0;
	private static final int SAFE_FALL = 3;
	private static final int BUCKET_FALL = 20;
	private static final int WATER_FALL = 40;

	final ClientLevel level;
	final boolean breaking;
	final boolean placing;
	final boolean bucket;
	final boolean windCharges;
	private final ItemStack[] hotbar;
	private final Holder<Enchantment> efficiency;
	private final List<Danger> dangers;
	private final Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
	private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

	PathWorld(ClientLevel level, boolean breaking, boolean placing, boolean bucket, boolean windCharges, ItemStack[] hotbar,
			Holder<Enchantment> efficiency, List<Danger> dangers) {
		this.level = level;
		this.breaking = breaking;
		this.placing = placing;
		this.bucket = bucket;
		this.windCharges = windCharges;
		this.hotbar = hotbar;
		this.efficiency = efficiency;
		this.dangers = dangers;
	}

	BlockState state(int x, int y, int z) {
		if (y < this.level.getMinY() || y > this.level.getMaxY()) {
			return null;
		}
		long key = ChunkPos.asLong(x >> 4, z >> 4);
		LevelChunk chunk = this.chunks.get(key);
		if (chunk == null) {
			chunk = this.level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
			if (chunk == null) {
				return null;
			}
			this.chunks.put(key, chunk);
		}
		return chunk.getBlockState(this.cursor.set(x, y, z));
	}

	boolean loaded(int x, int z) {
		return state(x, this.level.getMinY(), z) != null;
	}

	boolean passable(int x, int y, int z) {
		BlockState state = state(x, y, z);
		return state != null && passable(state, x, y, z);
	}

	private boolean passable(BlockState state, int x, int y, int z) {
		if (state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.COBWEB)
				|| state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.NETHER_PORTAL)
				|| state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY)) {
			return false;
		}
		return state.getCollisionShape(this.level, this.cursor.set(x, y, z)).isEmpty();
	}

	boolean water(int x, int y, int z) {
		BlockState state = state(x, y, z);
		return state != null && state.getFluidState().is(FluidTags.WATER);
	}

	boolean standable(int x, int y, int z) {
		BlockState state = state(x, y, z);
		return state != null && !state.is(Blocks.MAGMA_BLOCK) && state.isFaceSturdy(this.level, this.cursor.set(x, y, z), Direction.UP);
	}

	boolean solid(int x, int y, int z) {
		BlockState state = state(x, y, z);
		return state != null && !state.getCollisionShape(this.level, this.cursor.set(x, y, z)).isEmpty();
	}

	double clearCost(int x, int y, int z) {
		BlockState state = state(x, y, z);
		if (state == null) {
			return INFINITE;
		}
		if (passable(state, x, y, z)) {
			return 0.0;
		}
		return breakCost(state, x, y, z);
	}

	private double breakCost(BlockState state, int x, int y, int z) {
		if (!this.breaking || state.hasBlockEntity() || state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.NETHER_PORTAL)
				|| state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY)) {
			return INFINITE;
		}
		float hardness = state.getDestroySpeed(this.level, this.cursor.set(x, y, z));
		if (hardness < 0.0F) {
			return INFINITE;
		}
		for (Direction direction : Direction.values()) {
			BlockState next = state(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ());
			if (next != null && next.getFluidState().is(FluidTags.LAVA)) {
				return INFINITE;
			}
		}
		double ticks = 1.0;
		if (hardness > 0.0F) {
			float best = 0.0F;
			for (ItemStack stack : this.hotbar) {
				best = Math.max(best, score(stack, state));
			}
			double progress = best / hardness;
			ticks = progress >= 1.0 ? 1.0 : Math.ceil(1.0 / progress);
		}
		BlockState above = state(x, y + 1, z);
		double extra = above != null && above.getBlock() instanceof FallingBlock ? FALLING_ABOVE : 0.0;
		return ticks + BREAK_EXTRA + extra;
	}

	float score(ItemStack stack, BlockState state) {
		float speed = stack.getDestroySpeed(state);
		if (speed > 1.0F && this.efficiency != null) {
			int level = EnchantmentHelper.getItemEnchantmentLevel(this.efficiency, stack);
			if (level > 0) {
				speed += level * level + 1;
			}
		}
		boolean wrong = state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state);
		return speed / (wrong ? 100.0F : 30.0F);
	}

	double danger(int x, int y, int z) {
		double cost = 0.0;
		for (Danger danger : this.dangers) {
			double dx = danger.at().x - (x + 0.5);
			double dy = danger.at().y - y;
			double dz = danger.at().z - (z + 0.5);
			double distance = Math.sqrt(dx * dx + dy * dy * 0.5 + dz * dz);
			if (distance < danger.radius()) {
				cost += (danger.radius() - distance) * danger.weight();
			}
		}
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if (lava(x + direction.getStepX(), y, z + direction.getStepZ()) || lava(x + direction.getStepX(), y - 1, z + direction.getStepZ())) {
				cost += LAVA_NEAR;
				break;
			}
		}
		return cost;
	}

	private boolean lava(int x, int y, int z) {
		BlockState state = state(x, y, z);
		return state != null && state.getFluidState().is(FluidTags.LAVA);
	}

	int maxFall() {
		return this.bucket ? BUCKET_FALL : SAFE_FALL;
	}

	static int waterFall() {
		return WATER_FALL;
	}

	record Danger(Vec3 at, double radius, double weight) {
	}
}
