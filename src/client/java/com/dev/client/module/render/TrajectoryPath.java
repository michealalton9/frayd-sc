package com.dev.client.module.render;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

record TrajectoryPath(List<Vec3> points, Entity hitEntity, boolean landed) {
	private static final int MAX_TICKS = 300;
	private static final double ENTITY_MARGIN = 0.3;

	static TrajectoryPath simulate(Level level, Vec3 start, Vec3 velocity, Physics physics, Predicate<Entity> ignored) {
		List<Vec3> points = new ArrayList<>();
		points.add(start);
		Vec3 pos = start;
		Vec3 motion = velocity;

		for (int tick = 0; tick < MAX_TICKS; tick++) {
			if (physics.gravityFirst) {
				motion = motion.add(0.0, -physics.gravity, 0.0).scale(drag(level, pos, physics));
			}
			Vec3 next = pos.add(motion);

			BlockHitResult blockHit = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
			boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
			if (hitBlock) {
				next = blockHit.getLocation();
			}
			Entity hitEntity = null;
			double closest = Double.MAX_VALUE;
			AABB swept = new AABB(pos, next).inflate(1.0);
			for (Entity entity : level.getEntities((Entity) null, swept, e -> e.canBeHitByProjectile() && !ignored.test(e))) {
				Optional<Vec3> clip = entity.getBoundingBox().inflate(ENTITY_MARGIN).clip(pos, next);
				if (clip.isPresent() && pos.distanceToSqr(clip.get()) < closest) {
					closest = pos.distanceToSqr(clip.get());
					hitEntity = entity;
					next = clip.get();
				}
			}

			points.add(next);
			if (hitBlock || hitEntity != null) {
				return new TrajectoryPath(points, hitEntity, true);
			}
			pos = next;
			if (!physics.gravityFirst) {
				motion = motion.scale(drag(level, pos, physics)).add(0.0, -physics.gravity, 0.0);
			}
			if (pos.y < level.getMinY() - 64 || (physics == Physics.WIND_CHARGE && !level.hasChunkAt(BlockPos.containing(pos)))) {
				break;
			}
		}
		return new TrajectoryPath(points, null, false);
	}

	private static float drag(Level level, Vec3 pos, Physics physics) {
		return level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER) ? physics.waterDrag : physics.airDrag;
	}

	enum Physics {
		ARROW(0.05, 0.99F, 0.6F, false),
		TRIDENT(0.05, 0.99F, 0.99F, false),
		THROWABLE(0.03, 0.99F, 0.8F, true),
		POTION(0.05, 0.99F, 0.8F, true),
		WIND_CHARGE(0.0, 1.0F, 1.0F, true);

		final double gravity;
		final float airDrag;
		final float waterDrag;
		final boolean gravityFirst;

		Physics(double gravity, float airDrag, float waterDrag, boolean gravityFirst) {
			this.gravity = gravity;
			this.airDrag = airDrag;
			this.waterDrag = waterDrag;
			this.gravityFirst = gravityFirst;
		}
	}
}
