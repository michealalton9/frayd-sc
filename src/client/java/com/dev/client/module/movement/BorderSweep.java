package com.dev.client.module.movement;

import com.dev.client.config.WorldBorders.Border;

import java.util.ArrayList;
import java.util.List;

final class BorderSweep {
	private static final double CORNER_INSET = 0.7;

	private final String dimension;
	private final Border border;
	private final double reach;
	private final List<double[]> points;
	private final int lanes;
	private int next;
	private double[] resume;

	private BorderSweep(String dimension, Border border, double reach, List<double[]> points, int lanes) {
		this.dimension = dimension;
		this.border = border;
		this.reach = reach;
		this.points = points;
		this.lanes = lanes;
	}

	static BorderSweep plan(String dimension, Border border, double reach, double playerX, double playerZ) {
		double inset = Math.min(reach * CORNER_INSET, border.radius());
		double minX = border.centerX() - border.radius() + inset;
		double maxX = border.centerX() + border.radius() - inset;
		double minZ = border.centerZ() - border.radius() + inset;
		double maxZ = border.centerZ() + border.radius() - inset;
		if (minX > maxX) {
			minX = maxX = border.centerX();
		}
		if (minZ > maxZ) {
			minZ = maxZ = border.centerZ();
		}
		int lanes = Math.max(1, (int) Math.ceil((maxZ - minZ) / (reach * 2.0)) + 1);
		if (maxZ - minZ < 1.0) {
			lanes = 1;
		}
		boolean fromEast = playerX > border.centerX();
		boolean fromSouth = playerZ > border.centerZ();
		List<double[]> points = new ArrayList<>();
		for (int lane = 0; lane < lanes; lane++) {
			double t = lanes == 1 ? 0.5 : lane / (double) (lanes - 1);
			double z = fromSouth ? maxZ - (maxZ - minZ) * t : minZ + (maxZ - minZ) * t;
			boolean eastFirst = fromEast == (lane % 2 == 0);
			points.add(new double[] {eastFirst ? maxX : minX, z});
			points.add(new double[] {eastFirst ? minX : maxX, z});
		}
		return new BorderSweep(dimension, border, reach, points, lanes);
	}

	boolean matches(String dimension, Border border, double reach) {
		return this.dimension.equals(dimension) && this.border.equals(border) && Math.abs(this.reach - reach) < 1.0;
	}

	double[] target() {
		return this.resume != null ? this.resume : this.points.get(this.next);
	}

	boolean resuming() {
		return this.resume != null;
	}

	void reached() {
		if (this.resume != null) {
			this.resume = null;
		} else {
			this.next++;
		}
	}

	boolean done() {
		return this.resume == null && this.next >= this.points.size();
	}

	boolean started() {
		return this.next > 0;
	}

	void pauseAt(double x, double z) {
		if (started() && !done() && this.resume == null) {
			this.resume = new double[] {x, z};
		}
	}

	int lane() {
		return Math.min(this.lanes, this.next / 2 + 1);
	}

	int lanes() {
		return this.lanes;
	}

	List<double[]> remaining() {
		List<double[]> out = new ArrayList<>();
		if (this.resume != null) {
			out.add(this.resume);
		}
		out.addAll(this.points.subList(Math.min(this.next, this.points.size()), this.points.size()));
		return out;
	}
}
