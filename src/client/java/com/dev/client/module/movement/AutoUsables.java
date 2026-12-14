package com.dev.client.module.movement;

import com.dev.client.hook.Access;
import com.dev.client.module.combat.Hotbar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.function.Predicate;

final class AutoUsables {
	private static final int EAT_TIMEOUT = 80;
	private static final double SAFE_FALL = 3.5;
	private static final double CLUTCH_LOOK = 14.0;
	private static final double CLUTCH_USE = 3.2;
	private static final int PICKUP_TIMEOUT = 30;
	private static final double DANGER_RANGE = 6.0;
	private static final double PEARL_SPEED = 1.5;
	private static final double PEARL_GRAVITY = 0.03;
	private static final double PEARL_DRAG = 0.99;
	private static final double PEARL_LAND = 1.6;

	private Predicate<ItemStack> allowed = stack -> false;
	private int eatTicks;
	private boolean eating;
	private boolean clutching;
	private BlockPos water;
	private int pickupTicks;
	private int pearlTicks;
	private Vec3 pearlFrom;

	void allow(Predicate<ItemStack> allowed) {
		this.allowed = allowed;
	}

	boolean allows(ItemStack stack) {
		return !stack.isEmpty() && this.allowed.test(stack);
	}

	boolean busy() {
		return this.eating || this.clutching || this.water != null || this.pearlTicks > 0;
	}

	boolean urgent() {
		return this.clutching;
	}

	void reset(Minecraft mc) {
		if (this.eating) {
			mc.options.keyUse.setDown(false);
		}
		this.eating = false;
		this.clutching = false;
		this.water = null;
		this.pearlTicks = 0;
	}

	static boolean inDanger(Minecraft mc, LocalPlayer player) {
		AABB area = player.getBoundingBox().inflate(DANGER_RANGE);
		return !mc.level.getEntities((Entity) null, area, entity -> entity instanceof Enemy && entity.isAlive()).isEmpty();
	}

	boolean hasFood(LocalPlayer player) {
		return Hotbar.find(player, this::isFood) != Hotbar.NOT_FOUND;
	}

	private boolean isFood(ItemStack stack) {
		return allows(stack) && stack.get(DataComponents.FOOD) != null;
	}

	boolean eat(Minecraft mc, LocalPlayer player, int below) {
		if (this.eating) {
			if (!player.isUsingItem() && this.eatTicks > 2 || ++this.eatTicks > EAT_TIMEOUT) {
				mc.options.keyUse.setDown(false);
				this.eating = false;
				return false;
			}
			return true;
		}
		boolean hungry = player.getFoodData().getFoodLevel() <= below || player.getHealth() < 10.0F && player.getFoodData().getFoodLevel() < 20;
		if (!hungry || !player.canEat(false) || !player.onGround() || player.isUsingItem() || inDanger(mc, player)) {
			return false;
		}
		if (!PathWalker.select(player, this::isFood)) {
			return false;
		}
		Access.startUseItem(mc);
		mc.options.keyUse.setDown(true);
		this.eating = true;
		this.eatTicks = 0;
		return true;
	}

	boolean clutch(Minecraft mc, LocalPlayer player, HumanAim aim) {
		if (this.water != null) {
			return pickUp(mc, player, aim);
		}
		boolean falling = !player.onGround() && !player.isInWater() && !player.isFallFlying() && player.getDeltaMovement().y < -0.3;
		if (!falling || Boolean.TRUE.equals(mc.level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, player.blockPosition()))) {
			this.clutching = false;
			return false;
		}
		Vec3 feet = player.position();
		BlockHitResult ground = mc.level.clip(new ClipContext(feet, feet.add(0.0, -40.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,
				CollisionContext.empty()));
		if (ground.getType() != HitResult.Type.BLOCK || mc.level.getFluidState(ground.getBlockPos()).is(FluidTags.WATER)) {
			this.clutching = false;
			return false;
		}
		double height = feet.y - ground.getLocation().y;
		if (player.fallDistance + height <= SAFE_FALL || height > CLUTCH_LOOK) {
			this.clutching = false;
			return false;
		}
		if (!PathWalker.select(player, stack -> allows(stack) && stack.is(Items.WATER_BUCKET))) {
			this.clutching = false;
			return false;
		}
		this.clutching = true;
		aim.face(player, player.getYRot(), 90.0F, true);
		double reach = CLUTCH_USE - player.getDeltaMovement().y;
		if (height <= reach && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP) {
			Access.startUseItem(mc);
			this.water = hit.getBlockPos().above();
			this.pickupTicks = 0;
			this.clutching = false;
		}
		return true;
	}

	private boolean pickUp(Minecraft mc, LocalPlayer player, HumanAim aim) {
		if (++this.pickupTicks > PICKUP_TIMEOUT || !mc.level.getFluidState(this.water).isSource()) {
			this.water = null;
			return false;
		}
		if (!player.onGround() && !player.isInWater()) {
			return true;
		}
		aim.look(player, Vec3.atCenterOf(this.water).add(0.0, -0.3, 0.0), true);
		if (aim.settled(player) && PathWalker.select(player, stack -> stack.is(Items.BUCKET))) {
			Access.startUseItem(mc);
			this.water = null;
			return false;
		}
		return true;
	}

	boolean awaitingPearl(LocalPlayer player) {
		if (this.pearlTicks <= 0) {
			return false;
		}
		this.pearlTicks--;
		if (player.position().distanceTo(this.pearlFrom) > 4.0) {
			this.pearlTicks = 0;
		}
		return this.pearlTicks > 0;
	}

	boolean throwPearl(Minecraft mc, LocalPlayer player, HumanAim aim, Vec3 landing) {
		if (player.getHealth() <= 10.0F || !player.onGround() || inDanger(mc, player)) {
			return false;
		}
		if (Hotbar.find(player, stack -> allows(stack) && stack.is(Items.ENDER_PEARL)) == Hotbar.NOT_FOUND) {
			return false;
		}
		float[] rotation = solvePearl(mc, player, landing);
		if (rotation == null) {
			return false;
		}
		aim.face(player, rotation[0], rotation[1], true);
		if (!aim.settled(player) || !PathWalker.select(player, stack -> allows(stack) && stack.is(Items.ENDER_PEARL))) {
			return true;
		}
		Access.startUseItem(mc);
		this.pearlFrom = player.position();
		this.pearlTicks = 60;
		return true;
	}

	private static float[] solvePearl(Minecraft mc, LocalPlayer player, Vec3 landing) {
		Vec3 eyes = player.getEyePosition().add(0.0, -0.1, 0.0);
		float yaw = (float) (Mth.atan2(landing.z - eyes.z, landing.x - eyes.x) * Mth.RAD_TO_DEG) - 90.0F;
		float best = Float.NaN;
		double bestMiss = PEARL_LAND;
		for (float pitch = -45.0F; pitch <= 40.0F; pitch += 1.0F) {
			Vec3 end = simulate(mc, eyes, Vec3.directionFromRotation(pitch, yaw).scale(PEARL_SPEED));
			if (end == null) {
				continue;
			}
			double miss = end.distanceTo(landing);
			if (miss < bestMiss) {
				bestMiss = miss;
				best = pitch;
			}
		}
		return Float.isNaN(best) ? null : new float[]{yaw, best};
	}

	private static Vec3 simulate(Minecraft mc, Vec3 start, Vec3 velocity) {
		Vec3 pos = start;
		Vec3 motion = velocity;
		for (int tick = 0; tick < 120; tick++) {
			motion = motion.add(0.0, -PEARL_GRAVITY, 0.0).scale(PEARL_DRAG);
			Vec3 next = pos.add(motion);
			BlockHitResult hit = mc.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
			if (hit.getType() != HitResult.Type.MISS) {
				return hit.getDirection() == Direction.UP ? hit.getLocation() : null;
			}
			pos = next;
		}
		return null;
	}
}
