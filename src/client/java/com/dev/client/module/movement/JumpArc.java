package com.dev.client.module.movement;

import com.dev.client.module.ModuleManager;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class JumpArc {
	private static final int MAX_TICKS = 24;
	private static final double EPSILON = 1.0E-7;

	private JumpArc() {
	}

	static boolean clears(LocalPlayer player, Level level, int walkTicks, double top) {
		AABB box = player.getBoundingBox();
		Vec3 motion = player.getDeltaMovement();
		for (int i = 0; i < walkTicks; i++) {
			float friction = friction(level, box);
			motion = accelerate(player, motion, true, friction);
			Vec3 moved = Entity.collideBoundingBox(player, motion, box, level, List.of());
			if (horizontalHit(motion, moved)) {
				return false;
			}
			box = box.move(moved);
			boolean landed = motion.y < 0.0 && Math.abs(moved.y - motion.y) > EPSILON;
			if (!landed) {
				return false;
			}
			double f = friction * 0.91;
			motion = new Vec3(motion.x * f, -gravity(player, 0.0) * 0.98, motion.z * f);
		}
		motion = jump(player, level, box, motion);
		boolean ground = true;
		for (int i = 0; i < MAX_TICKS; i++) {
			float friction = ground ? friction(level, box) : 1.0F;
			motion = accelerate(player, motion, ground, friction);
			Vec3 moved = Entity.collideBoundingBox(player, motion, box, level, List.of());
			if (horizontalHit(motion, moved)) {
				return false;
			}
			box = box.move(moved);
			boolean vertical = Math.abs(moved.y - motion.y) > EPSILON;
			if (vertical && motion.y < 0.0) {
				return box.minY > top;
			}
			double y = vertical ? 0.0 : motion.y;
			y = (y - gravity(player, y)) * 0.98;
			double f = friction * 0.91;
			motion = new Vec3(motion.x * f, y, motion.z * f);
			ground = false;
		}
		return false;
	}

	private static Vec3 jump(LocalPlayer player, Level level, AABB box, Vec3 motion) {
		double power = player.getAttributeValue(Attributes.JUMP_STRENGTH) * jumpFactor(level, box) + player.getJumpBoostPower();
		Vec3 jumped = new Vec3(motion.x, Math.max(power, motion.y), motion.z);
		if (player.isSprinting()) {
			float yaw = player.getYRot() * Mth.DEG_TO_RAD;
			jumped = jumped.add(-Mth.sin(yaw) * 0.2, 0.0, Mth.cos(yaw) * 0.2);
		}
		return jumped;
	}

	private static Vec3 accelerate(LocalPlayer player, Vec3 motion, boolean ground, float friction) {
		Speed speed = ModuleManager.get(Speed.class);
		if (speed.applies(player, ground)) {
			Vec3 forced = speed.horizontal(player);
			return new Vec3(forced.x, motion.y, forced.z);
		}
		float amount = ground ? player.getSpeed() * (0.21600002F / (friction * friction * friction)) : (player.isSprinting() ? 0.025999999F : 0.02F);
		return motion.add(input(player, amount));
	}

	private static Vec3 input(LocalPlayer player, float amount) {
		Vec3 input = new Vec3(player.xxa, player.yya, player.zza);
		double length = input.lengthSqr();
		if (length < EPSILON) {
			return Vec3.ZERO;
		}
		Vec3 scaled = (length > 1.0 ? input.normalize() : input).scale(amount);
		float yaw = player.getYRot() * Mth.DEG_TO_RAD;
		double sin = Mth.sin(yaw);
		double cos = Mth.cos(yaw);
		return new Vec3(scaled.x * cos - scaled.z * sin, scaled.y, scaled.z * cos + scaled.x * sin);
	}

	private static double gravity(LocalPlayer player, double y) {
		double gravity = player.getGravity();
		if (y <= 0.0 && player.hasEffect(MobEffects.SLOW_FALLING)) {
			return Math.min(gravity, 0.01);
		}
		return gravity;
	}

	private static float friction(Level level, AABB box) {
		return level.getBlockState(below(box)).getBlock().getFriction();
	}

	private static float jumpFactor(Level level, AABB box) {
		BlockPos inside = BlockPos.containing(box.getCenter().x, box.minY, box.getCenter().z);
		float factor = level.getBlockState(inside).getBlock().getJumpFactor();
		return factor == 1.0F ? level.getBlockState(below(box)).getBlock().getJumpFactor() : factor;
	}

	private static BlockPos below(AABB box) {
		return BlockPos.containing(box.getCenter().x, box.minY - 0.500001, box.getCenter().z);
	}

	private static boolean horizontalHit(Vec3 wanted, Vec3 moved) {
		return Math.abs(wanted.x - moved.x) > EPSILON || Math.abs(wanted.z - moved.z) > EPSILON;
	}
}
