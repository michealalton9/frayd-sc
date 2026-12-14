package com.dev.client.module.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.List;

record PathStep(Move move, BlockPos from, BlockPos to, List<BlockPos> breaks, BlockPos place, Direction placeFace, double cost) {
	enum Move {
		TRAVERSE,
		DIAGONAL,
		ASCEND,
		DESCEND,
		PILLAR,
		DOWN,
		SWIM_UP,
		WIND_JUMP
	}

	record Path(List<PathStep> steps, boolean complete, BlockPos end) {
	}

	record Goal(int x, Integer y, int z) {
		private static final double REACH_XZ = 1.5;

		boolean reached(BlockPos pos) {
			double dx = pos.getX() + 0.5 - (this.x + 0.5);
			double dz = pos.getZ() + 0.5 - (this.z + 0.5);
			return dx * dx + dz * dz <= REACH_XZ * REACH_XZ && (this.y == null || Math.abs(pos.getY() - this.y) <= 1);
		}

		double heuristic(BlockPos pos) {
			double dx = pos.getX() - this.x;
			double dz = pos.getZ() - this.z;
			double horizontal = Math.sqrt(dx * dx + dz * dz) * PathWorld.SPRINT;
			return this.y == null ? horizontal : horizontal + Math.abs(pos.getY() - this.y) * PathWorld.VERTICAL;
		}

		double distance(double fromX, double fromZ) {
			double dx = fromX - (this.x + 0.5);
			double dz = fromZ - (this.z + 0.5);
			return Math.sqrt(dx * dx + dz * dz);
		}

		String describe() {
			return this.x + (this.y == null ? "" : " / " + this.y) + " / " + this.z;
		}
	}
}
