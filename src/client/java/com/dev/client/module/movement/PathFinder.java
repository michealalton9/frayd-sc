package com.dev.client.module.movement;

import com.dev.client.module.movement.PathStep.Goal;
import com.dev.client.module.movement.PathStep.Move;
import com.dev.client.module.movement.PathStep.Path;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.BooleanSupplier;

final class PathFinder {
	private static final int MAX_NODES = 150_000;
	private static final long MAX_NANOS = 2_500_000_000L;
	private static final double MIN_PROGRESS = 4.0;
	private static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

	private final PathWorld world;
	private final Goal goal;
	private final Long2ObjectOpenHashMap<Node> nodes = new Long2ObjectOpenHashMap<>();
	private final PriorityQueue<Entry> open = new PriorityQueue<>();

	private PathFinder(PathWorld world, Goal goal) {
		this.world = world;
		this.goal = goal;
	}

	static Path find(PathWorld world, BlockPos start, Goal goal, BooleanSupplier cancelled) {
		return new PathFinder(world, goal).run(start, cancelled);
	}

	private Path run(BlockPos start, BooleanSupplier cancelled) {
		long deadline = System.nanoTime() + MAX_NANOS;
		Node first = new Node(start, 0.0, this.goal.heuristic(start), null, null);
		this.nodes.put(start.asLong(), first);
		this.open.add(new Entry(first, first.h));
		Node best = first;
		int expanded = 0;
		while (!this.open.isEmpty()) {
			Entry entry = this.open.poll();
			Node node = entry.node;
			if (node.closed || entry.f > node.g + node.h + 1.0E-6) {
				continue;
			}
			node.closed = true;
			if (this.goal.reached(node.pos)) {
				return build(node, true);
			}
			if (node.h < best.h) {
				best = node;
			}
			if (++expanded >= MAX_NODES || (expanded & 255) == 0 && (System.nanoTime() > deadline || cancelled.getAsBoolean())) {
				break;
			}
			expand(node);
		}
		if (cancelled.getAsBoolean() || best == first || first.h - best.h < MIN_PROGRESS) {
			return null;
		}
		return build(best, false);
	}

	private static Path build(Node end, boolean complete) {
		List<PathStep> steps = new ArrayList<>();
		for (Node node = end; node.step != null; node = node.parent) {
			steps.add(node.step);
		}
		Collections.reverse(steps);
		return new Path(steps, complete, end.pos);
	}

	private void offer(Node from, PathStep step) {
		if (step.cost() >= PathWorld.INFINITE) {
			return;
		}
		double g = from.g + step.cost();
		long key = step.to().asLong();
		Node node = this.nodes.get(key);
		if (node == null) {
			node = new Node(step.to(), g, this.goal.heuristic(step.to()), from, step);
			this.nodes.put(key, node);
		} else if (node.closed || g >= node.g) {
			return;
		} else {
			node.g = g;
			node.parent = from;
			node.step = step;
		}
		this.open.add(new Entry(node, g + node.h));
	}

	private void expand(Node node) {
		BlockPos p = node.pos;
		int x = p.getX();
		int y = p.getY();
		int z = p.getZ();
		PathWorld w = this.world;
		boolean inWater = w.water(x, y, z);
		boolean grounded = w.standable(x, y - 1, z);
		for (Direction d : Direction.Plane.HORIZONTAL) {
			int nx = x + d.getStepX();
			int nz = z + d.getStepZ();
			if (!w.loaded(nx, nz)) {
				continue;
			}
			traverse(node, d, nx, y, nz, inWater, grounded);
			if (grounded || inWater) {
				ascend(node, d, nx, y, nz);
				windJump(node, d, nx, y, nz, grounded);
			}
			descend(node, d, nx, y, nz);
		}
		for (int[] diagonal : DIAGONALS) {
			diagonal(node, x, y, z, diagonal[0], diagonal[1]);
		}
		if (grounded && w.placing) {
			double head = w.clearCost(x, y + 2, z);
			offer(node, new PathStep(Move.PILLAR, p, p.above(), breaks(head, new BlockPos(x, y + 2, z)), p, Direction.UP,
					PathWorld.PILLAR + head + w.danger(x, y + 1, z)));
		}
		if (inWater && w.passable(x, y + 1, z)) {
			offer(node, new PathStep(Move.SWIM_UP, p, p.above(), List.of(), null, null, PathWorld.WATER + w.danger(x, y + 1, z)));
		}
		if (grounded || inWater) {
			double dig = w.clearCost(x, y - 1, z);
			if (dig > 0.0 && dig < PathWorld.INFINITE && (w.standable(x, y - 2, z) || w.water(x, y - 1, z))) {
				offer(node, new PathStep(Move.DOWN, p, p.below(), List.of(p.below()), null, null, dig + PathWorld.FALL + w.danger(x, y - 1, z)));
			}
		}
	}

	private void traverse(Node node, Direction d, int nx, int y, int nz, boolean inWater, boolean grounded) {
		PathWorld w = this.world;
		double head = w.clearCost(nx, y + 1, nz);
		double feet = w.clearCost(nx, y, nz);
		if (head >= PathWorld.INFINITE || feet >= PathWorld.INFINITE) {
			return;
		}
		BlockPos to = new BlockPos(nx, y, nz);
		List<BlockPos> breaks = breaks(head, to.above(), feet, to);
		boolean water = inWater || w.water(nx, y, nz);
		double base = (water ? PathWorld.WATER : PathWorld.SPRINT) + head + feet + w.danger(nx, y, nz);
		if (w.standable(nx, y - 1, nz) || w.water(nx, y, nz)) {
			offer(node, new PathStep(Move.TRAVERSE, node.pos, to, breaks, null, null, base));
			return;
		}
		if (!w.placing || !grounded || inWater) {
			return;
		}
		BlockState floor = w.state(nx, y - 1, nz);
		if (floor == null || !floor.canBeReplaced() || !floor.getFluidState().isEmpty() && !w.water(nx, y - 1, nz)) {
			return;
		}
		if (w.solid(nx, y - 2, nz) || !w.passable(nx, y - 1, nz)) {
			return;
		}
		offer(node, new PathStep(Move.TRAVERSE, node.pos, to, breaks, to.below(), d, base + PathWorld.BRIDGE));
	}

	private void ascend(Node node, Direction d, int nx, int y, int nz) {
		PathWorld w = this.world;
		BlockPos p = node.pos;
		if (!w.standable(nx, y, nz)) {
			return;
		}
		double top = w.clearCost(p.getX(), y + 2, p.getZ());
		double head = w.clearCost(nx, y + 2, nz);
		double feet = w.clearCost(nx, y + 1, nz);
		if (top >= PathWorld.INFINITE || head >= PathWorld.INFINITE || feet >= PathWorld.INFINITE) {
			return;
		}
		BlockPos to = new BlockPos(nx, y + 1, nz);
		offer(node, new PathStep(Move.ASCEND, p, to, breaks(top, p.above(2), head, to.above(), feet, to), null, null,
				PathWorld.SPRINT + PathWorld.JUMP + top + head + feet + w.danger(nx, y + 1, nz)));
	}

	private void descend(Node node, Direction d, int nx, int y, int nz) {
		PathWorld w = this.world;
		if (w.standable(nx, y - 1, nz) || w.water(nx, y, nz)) {
			return;
		}
		double head = w.clearCost(nx, y + 1, nz);
		double feet = w.clearCost(nx, y, nz);
		if (head >= PathWorld.INFINITE || feet >= PathWorld.INFINITE) {
			return;
		}
		int maxFall = w.maxFall();
		for (int fall = 1; fall <= PathWorld.waterFall(); fall++) {
			int landY = y - fall;
			if (!w.passable(nx, landY, nz)) {
				return;
			}
			boolean water = w.water(nx, landY, nz);
			if (water || w.standable(nx, landY - 1, nz)) {
				if (!water && fall > maxFall) {
					return;
				}
				BlockPos to = new BlockPos(nx, landY, nz);
				double bucket = !water && fall > 3 ? 10.0 : 0.0;
				offer(node, new PathStep(Move.DESCEND, node.pos, to, breaks(head, new BlockPos(nx, y + 1, nz), feet, new BlockPos(nx, y, nz)), null,
						null, PathWorld.SPRINT + head + feet + fall * PathWorld.FALL + bucket + w.danger(nx, landY, nz)));
				return;
			}
		}
	}

	private void diagonal(Node node, int x, int y, int z, int dx, int dz) {
		PathWorld w = this.world;
		int nx = x + dx;
		int nz = z + dz;
		if (!w.loaded(nx, nz) || !w.passable(nx, y, nz) || !w.passable(nx, y + 1, nz)) {
			return;
		}
		if (!w.standable(nx, y - 1, nz) && !w.water(nx, y, nz)) {
			return;
		}
		if (!w.passable(nx, y, z) || !w.passable(nx, y + 1, z) || !w.passable(x, y, nz) || !w.passable(x, y + 1, nz)) {
			return;
		}
		boolean water = w.water(x, y, z) || w.water(nx, y, nz);
		offer(node, new PathStep(Move.DIAGONAL, node.pos, new BlockPos(nx, y, nz), List.of(), null, null,
				(water ? PathWorld.WATER * Math.sqrt(2.0) : PathWorld.DIAGONAL) + w.danger(nx, y, nz)));
	}

	private void windJump(Node node, Direction d, int nx, int y, int nz, boolean grounded) {
		PathWorld w = this.world;
		BlockPos p = node.pos;
		if (!w.windCharges || !grounded) {
			return;
		}
		for (int rise = 2; rise <= 4; rise++) {
			if (!w.passable(p.getX(), y + rise + 1, p.getZ())) {
				return;
			}
			if (w.standable(nx, y + rise - 1, nz) && w.passable(nx, y + rise, nz) && w.passable(nx, y + rise + 1, nz)) {
				BlockPos to = new BlockPos(nx, y + rise, nz);
				offer(node, new PathStep(Move.WIND_JUMP, p, to, List.of(), null, null, PathWorld.WIND_JUMP + rise + w.danger(nx, y + rise, nz)));
				return;
			}
		}
	}

	private static List<BlockPos> breaks(Object... costsAndPositions) {
		List<BlockPos> breaks = new ArrayList<>();
		for (int i = 0; i + 1 < costsAndPositions.length; i += 2) {
			if ((double) costsAndPositions[i] > 0.0) {
				breaks.add((BlockPos) costsAndPositions[i + 1]);
			}
		}
		return breaks;
	}

	private static final class Node {
		private final BlockPos pos;
		private final double h;
		private double g;
		private Node parent;
		private PathStep step;
		private boolean closed;

		private Node(BlockPos pos, double g, double h, Node parent, PathStep step) {
			this.pos = pos;
			this.g = g;
			this.h = h;
			this.parent = parent;
			this.step = step;
		}
	}

	private record Entry(Node node, double f) implements Comparable<Entry> {
		@Override
		public int compareTo(Entry other) {
			return Double.compare(this.f, other.f);
		}
	}
}
