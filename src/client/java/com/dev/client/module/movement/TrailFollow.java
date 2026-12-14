package com.dev.client.module.movement;

import com.dev.client.module.render.PlayerDiEsti;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class TrailFollow {
	private static final double KEEP_ANGLE = 75.0;
	private static final double BEHIND_SLACK = 32.0;
	private static final double TURN_BLEND = 0.5;

	private Vec3 heading;
	private Vec3 lostFrom;

	void reset() {
		this.heading = null;
		this.lostFrom = null;
	}

	boolean started() {
		return this.heading != null;
	}

	double lostFor(Vec3 player) {
		return this.lostFrom == null ? 0.0 : Math.hypot(player.x - this.lostFrom.x, player.z - this.lostFrom.z);
	}

	Step next(Vec3 player, List<PlayerDiEsti.Direction> directions, double ahead) {
		PlayerDiEsti.Direction best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (PlayerDiEsti.Direction direction : directions) {
			double score;
			if (this.heading == null) {
				score = direction.strength();
			} else {
				double cos = direction.dirX() * this.heading.x + direction.dirZ() * this.heading.z;
				double toward = (direction.x() - player.x) * this.heading.x + (direction.z() - player.z) * this.heading.z;
				if (cos < Math.cos(Math.toRadians(KEEP_ANGLE)) || toward < -BEHIND_SLACK) {
					continue;
				}
				score = direction.strength() * cos;
			}
			if (score > bestScore) {
				best = direction;
				bestScore = score;
			}
		}
		if (best != null) {
			Vec3 dir = new Vec3(best.dirX(), 0.0, best.dirZ());
			this.heading = this.heading == null ? dir : this.heading.scale(1.0 - TURN_BLEND).add(dir.scale(TURN_BLEND)).normalize();
			this.lostFrom = null;
			return new Step(best.x() + best.dirX() * ahead, best.z() + best.dirZ() * ahead, true);
		}
		if (this.heading == null) {
			return null;
		}
		if (this.lostFrom == null) {
			this.lostFrom = player;
		}
		return new Step(player.x + this.heading.x * ahead, player.z + this.heading.z * ahead, false);
	}

	record Step(double x, double z, boolean onTrail) {
	}
}
