package com.dev.client.module.render;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class TrailMap {
	private static final int MIN_BRANCH = 4;
	private static final int DIRECTION_SPAN = 6;
	private static final int EDGE_MARGIN = 2;
	private static final double CONTACT_WEIGHT = 1.0;
	private static final double OPPORTUNITY_WEIGHT = 0.01;
	private static final double OPPORTUNITY_CAP = 2.0;
	private static final int[][] AROUND = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

	private TrailMap() {
	}

	static List<Path> estimate(Long2ObjectMap<Evidence> evidence, int centerX, int centerZ, int scanRadius, int simRadius, double threshold) {
		int half = scanRadius + simRadius;
		int size = half * 2 + 1;
		int originX = centerX - half;
		int originZ = centerZ - half;
		double[][] presence = new double[size + 1][size + 1];
		double[][] contact = new double[size + 1][size + 1];
		for (Long2ObjectMap.Entry<Evidence> entry : evidence.long2ObjectEntrySet()) {
			Evidence e = entry.getValue();
			int i = e.chunkX() - originX;
			int j = e.chunkZ() - originZ;
			if (i < 0 || j < 0 || i >= size || j >= size) {
				continue;
			}
			presence[i + 1][j + 1] = e.presence() - Math.min(OPPORTUNITY_CAP, e.opportunities() * OPPORTUNITY_WEIGHT);
			contact[i + 1][j + 1] = e.contact();
		}
		prefix(presence, size);
		prefix(contact, size);
		double[][] field = new double[size][size];
		boolean[][] active = new boolean[size][size];
		double presenceScale = 1.0 / (simRadius + 1);
		for (int i = 0; i < size; i++) {
			for (int j = 0; j < size; j++) {
				double near = Math.max(0.0, window(presence, size, i, j, simRadius)) * presenceScale;
				double touched = window(contact, size, i, j, 1) * CONTACT_WEIGHT;
				field[i][j] = near + touched;
				active[i][j] = field[i][j] >= threshold;
			}
		}
		boolean[][] region = new boolean[size][];
		for (int i = 0; i < size; i++) {
			region[i] = active[i].clone();
		}
		thin(active, size);
		unstair(active, size);
		List<List<int[]>> branches = branches(active, size);
		List<Path> paths = new ArrayList<>();
		for (List<int[]> branch : branches) {
			if (branch.size() < MIN_BRANCH) {
				continue;
			}
			double sum = 0.0;
			List<int[]> chunks = new ArrayList<>(branch.size());
			for (int[] cell : branch) {
				sum += field[cell[0]][cell[1]];
				chunks.add(new int[]{cell[0] + originX, cell[1] + originZ});
			}
			double strength = sum / branch.size() / threshold;
			List<Exit> exits = new ArrayList<>(2);
			addExit(exits, chunks, active, region, size, originX, originZ, centerX, centerZ, scanRadius, strength, true);
			addExit(exits, chunks, active, region, size, originX, originZ, centerX, centerZ, scanRadius, strength, false);
			paths.add(new Path(List.copyOf(chunks), List.copyOf(exits), strength));
		}
		paths.sort(Comparator.comparingDouble(Path::strength).reversed());
		return paths;
	}

	private static void addExit(List<Exit> exits, List<int[]> chunks, boolean[][] skeleton, boolean[][] region, int size, int originX, int originZ,
			int centerX, int centerZ, int scanRadius, double strength, boolean atEnd) {
		int last = atEnd ? chunks.size() - 1 : 0;
		int[] end = chunks.get(last);
		if (neighbors(skeleton, size, end[0] - originX, end[1] - originZ) != 1) {
			return;
		}
		int back = atEnd ? Math.max(0, last - DIRECTION_SPAN) : Math.min(chunks.size() - 1, DIRECTION_SPAN);
		int[] from = chunks.get(back);
		double dx = end[0] - from[0];
		double dz = end[1] - from[1];
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0) {
			return;
		}
		dx /= length;
		dz /= length;
		double x = end[0];
		double z = end[1];
		while (true) {
			double nx = x + dx;
			double nz = z + dz;
			int i = (int) Math.round(nx) - originX;
			int j = (int) Math.round(nz) - originZ;
			if (!at(region, size, i, j)) {
				break;
			}
			x = nx;
			z = nz;
		}
		int exitX = (int) Math.round(x);
		int exitZ = (int) Math.round(z);
		if (Math.max(Math.abs(exitX - centerX), Math.abs(exitZ - centerZ)) < scanRadius - EDGE_MARGIN) {
			return;
		}
		exits.add(new Exit(exitX, exitZ, dx, dz, strength));
	}

	private static void prefix(double[][] grid, int size) {
		for (int i = 1; i <= size; i++) {
			for (int j = 1; j <= size; j++) {
				grid[i][j] += grid[i - 1][j] + grid[i][j - 1] - grid[i - 1][j - 1];
			}
		}
	}

	private static double window(double[][] sums, int size, int i, int j, int radius) {
		int x0 = Math.max(0, i - radius);
		int z0 = Math.max(0, j - radius);
		int x1 = Math.min(size - 1, i + radius) + 1;
		int z1 = Math.min(size - 1, j + radius) + 1;
		return sums[x1][z1] - sums[x0][z1] - sums[x1][z0] + sums[x0][z0];
	}

	private static boolean at(boolean[][] grid, int size, int i, int j) {
		return i >= 0 && j >= 0 && i < size && j < size && grid[i][j];
	}

	private static int neighbors(boolean[][] grid, int size, int i, int j) {
		int count = 0;
		for (int[] step : AROUND) {
			if (at(grid, size, i + step[0], j + step[1])) {
				count++;
			}
		}
		return count;
	}

	private static void thin(boolean[][] grid, int size) {
		List<int[]> remove = new ArrayList<>();
		boolean changed = true;
		while (changed) {
			changed = false;
			for (int pass = 0; pass < 2; pass++) {
				remove.clear();
				for (int i = 0; i < size; i++) {
					for (int j = 0; j < size; j++) {
						if (grid[i][j] && removable(grid, size, i, j, pass)) {
							remove.add(new int[]{i, j});
						}
					}
				}
				for (int[] cell : remove) {
					grid[cell[0]][cell[1]] = false;
				}
				changed |= !remove.isEmpty();
			}
		}
	}

	private static void unstair(boolean[][] grid, int size) {
		for (int i = 0; i < size; i++) {
			for (int j = 0; j < size; j++) {
				if (grid[i][j] && stairCorner(grid, size, i, j)) {
					grid[i][j] = false;
				}
			}
		}
	}

	private static boolean stairCorner(boolean[][] grid, int size, int i, int j) {
		boolean east = at(grid, size, i + 1, j);
		boolean west = at(grid, size, i - 1, j);
		boolean south = at(grid, size, i, j + 1);
		boolean north = at(grid, size, i, j - 1);
		if (east == west || south == north) {
			return false;
		}
		int ai = east ? i + 1 : i - 1;
		int bj = south ? j + 1 : j - 1;
		for (int[] step : AROUND) {
			int ni = i + step[0];
			int nj = j + step[1];
			if (!at(grid, size, ni, nj) || ni == ai && nj == j || ni == i && nj == bj) {
				continue;
			}
			boolean nearA = Math.abs(ni - ai) <= 1 && Math.abs(nj - j) <= 1;
			boolean nearB = Math.abs(ni - i) <= 1 && Math.abs(nj - bj) <= 1;
			if (!nearA && !nearB) {
				return false;
			}
		}
		return true;
	}

	private static boolean removable(boolean[][] grid, int size, int i, int j, int pass) {
		boolean p2 = at(grid, size, i, j - 1);
		boolean p3 = at(grid, size, i + 1, j - 1);
		boolean p4 = at(grid, size, i + 1, j);
		boolean p5 = at(grid, size, i + 1, j + 1);
		boolean p6 = at(grid, size, i, j + 1);
		boolean p7 = at(grid, size, i - 1, j + 1);
		boolean p8 = at(grid, size, i - 1, j);
		boolean p9 = at(grid, size, i - 1, j - 1);
		boolean[] ring = {p2, p3, p4, p5, p6, p7, p8, p9};
		int count = 0;
		int transitions = 0;
		for (int k = 0; k < 8; k++) {
			if (ring[k]) {
				count++;
			}
			if (!ring[k] && ring[(k + 1) % 8]) {
				transitions++;
			}
		}
		if (count < 2 || count > 6 || transitions != 1) {
			return false;
		}
		if (pass == 0) {
			return !(p2 && p4 && p6) && !(p4 && p6 && p8);
		}
		return !(p2 && p4 && p8) && !(p2 && p6 && p8);
	}

	private static List<List<int[]>> branches(boolean[][] grid, int size) {
		boolean[][] used = new boolean[size][size];
		List<List<int[]>> out = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			for (int j = 0; j < size; j++) {
				if (grid[i][j] && neighbors(grid, size, i, j) != 2) {
					for (int[] step : AROUND) {
						int ni = i + step[0];
						int nj = j + step[1];
						if (at(grid, size, ni, nj) && !used[ni][nj]) {
							List<int[]> branch = walk(grid, used, size, i, j, ni, nj);
							if (branch != null) {
								out.add(branch);
							}
						}
					}
				}
			}
		}
		for (int i = 0; i < size; i++) {
			for (int j = 0; j < size; j++) {
				if (grid[i][j] && !used[i][j] && neighbors(grid, size, i, j) == 2) {
					used[i][j] = true;
					for (int[] step : AROUND) {
						int ni = i + step[0];
						int nj = j + step[1];
						if (at(grid, size, ni, nj) && !used[ni][nj]) {
							List<int[]> branch = walk(grid, used, size, i, j, ni, nj);
							if (branch != null) {
								out.add(branch);
							}
							break;
						}
					}
				}
			}
		}
		return out;
	}

	private static List<int[]> walk(boolean[][] grid, boolean[][] used, int size, int startI, int startJ, int nextI, int nextJ) {
		List<int[]> branch = new ArrayList<>();
		branch.add(new int[]{startI, startJ});
		int prevI = startI;
		int prevJ = startJ;
		int i = nextI;
		int j = nextJ;
		while (true) {
			branch.add(new int[]{i, j});
			if (neighbors(grid, size, i, j) != 2) {
				break;
			}
			used[i][j] = true;
			int foundI = -1;
			int foundJ = -1;
			for (int[] step : AROUND) {
				int ni = i + step[0];
				int nj = j + step[1];
				if ((ni != prevI || nj != prevJ) && at(grid, size, ni, nj) && !(ni == startI && nj == startJ && branch.size() < 3)) {
					foundI = ni;
					foundJ = nj;
					break;
				}
			}
			if (foundI < 0 || used[foundI][foundJ] && neighbors(grid, size, foundI, foundJ) == 2) {
				break;
			}
			prevI = i;
			prevJ = j;
			i = foundI;
			j = foundJ;
		}
		if (branch.size() == 2 && neighbors(grid, size, startI, startJ) > 2 && neighbors(grid, size, i, j) > 2) {
			return null;
		}
		return branch;
	}

	record Evidence(int chunkX, int chunkZ, double presence, double opportunities, double contact, int y) {
	}

	record Exit(int chunkX, int chunkZ, double dirX, double dirZ, double strength) {
		double bearing() {
			double degrees = Math.toDegrees(Math.atan2(this.dirX, -this.dirZ));
			return degrees < 0.0 ? degrees + 360.0 : degrees;
		}
	}

	record Path(List<int[]> chunks, List<Exit> exits, double strength) {
	}
}
