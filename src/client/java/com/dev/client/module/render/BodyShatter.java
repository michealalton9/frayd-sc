package com.dev.client.module.render;

import com.dev.client.hook.Access;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class BodyShatter {
	private static final float UNIT = 1.0F / 16.0F;
	private static final float MODEL_OFFSET = -1.501F;
	private static final float EPSILON = 0.01F;

	private BodyShatter() {
	}

	interface Cuts {
		float[][] cuts(String part, float[] size);
	}

	record Launch(double outMin, double outRange, double upMin, double upRange) {
	}

	private record Box(Matrix4f pose, float[] lo, float[] hi, float[] min, float[] max, ModelPart.Polygon[] sides) {
	}

	static Cuts even(float piecePixels, int maxSplits) {
		return (part, size) -> {
			float[][] cuts = new float[3][];
			for (int axis = 0; axis < 3; axis++) {
				int splits = Math.clamp(Math.round(size[axis] / piecePixels), 1, maxSplits);
				cuts[axis] = new float[splits + 1];
				for (int i = 0; i <= splits; i++) {
					cuts[axis][i] = i / (float) splits;
				}
			}
			return cuts;
		};
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	static List<FrostShard> build(Minecraft mc, LivingEntityRenderState state, Vec3 origin, Vec3 centre, Random random,
			Cuts cuts, boolean byPart, Launch launch) {
		List<FrostShard> shards = new ArrayList<>();
		if (!(mc.getEntityRenderDispatcher().getRenderer(state) instanceof LivingEntityRenderer renderer)) {
			return shards;
		}
		Map<String, List<Box>> groups = new LinkedHashMap<>();
		try {
			EntityModel model = renderer.getModel();
			model.setupAnim(state);
			Map<String, ModelPart> layers = layers(model);
			PoseStack poseStack = new PoseStack();
			Vec3 offset = renderer.getRenderOffset(state);
			poseStack.translate(offset.x, offset.y, offset.z);
			poseStack.scale(state.scale, state.scale, state.scale);
			Access.setupRotations(renderer, state, poseStack, state.bodyRot, state.scale);
			poseStack.scale(-1.0F, -1.0F, 1.0F);
			Access.rendererScale(renderer, state, poseStack);
			poseStack.translate(0.0F, MODEL_OFFSET, 0.0F);
			model.root().visit(poseStack, (pose, path, index, cube) -> {
				String[] names = segments(path);
				String last = names.length == 0 ? "" : names[names.length - 1];
				ModelPart layer = layers.get(last);
				if (layer != null && !layer.visible) {
					return;
				}
				String part = names.length == 0 ? "" : names[0];
				split(new Matrix4f(pose.pose()), cube, part, cuts, byPart, groups);
			});
		} catch (RuntimeException e) {
			return shards;
		}
		for (List<Box> boxes : groups.values()) {
			FrostShard shard = piece(boxes, origin, centre, random, launch);
			if (shard != null) {
				shards.add(shard);
			}
		}
		return shards;
	}

	private static Map<String, ModelPart> layers(EntityModel<?> model) {
		Map<String, ModelPart> layers = new LinkedHashMap<>();
		if (model instanceof PlayerModel player) {
			layers.put("hat", player.hat);
			layers.put("jacket", player.jacket);
			layers.put("left_sleeve", player.leftSleeve);
			layers.put("right_sleeve", player.rightSleeve);
			layers.put("left_pants", player.leftPants);
			layers.put("right_pants", player.rightPants);
		}
		return layers;
	}

	private static String[] segments(String path) {
		return Arrays.stream(path.split("/")).filter(name -> !name.isEmpty()).toArray(String[]::new);
	}

	private static void split(Matrix4f pose, ModelPart.Cube cube, String part, Cuts cuts, boolean byPart, Map<String, List<Box>> groups) {
		float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (ModelPart.Polygon polygon : cube.polygons) {
			for (ModelPart.Vertex vertex : polygon.vertices()) {
				float[] position = {vertex.x(), vertex.y(), vertex.z()};
				for (int axis = 0; axis < 3; axis++) {
					min[axis] = Math.min(min[axis], position[axis]);
					max[axis] = Math.max(max[axis], position[axis]);
				}
			}
		}
		if (min[0] > max[0]) {
			return;
		}
		float[] size = {max[0] - min[0], max[1] - min[1], max[2] - min[2]};
		float[][] fractions = cuts.cuts(part, size);
		ModelPart.Polygon[] sides = new ModelPart.Polygon[6];
		for (int face = 0; face < 6; face++) {
			sides[face] = polygonAt(cube, face / 2, (face & 1) == 1 ? max[face / 2] : min[face / 2]);
		}
		for (int i = 0; i < fractions[0].length - 1; i++) {
			for (int j = 0; j < fractions[1].length - 1; j++) {
				for (int k = 0; k < fractions[2].length - 1; k++) {
					int[] index = {i, j, k};
					float[] lo = new float[3];
					float[] hi = new float[3];
					for (int axis = 0; axis < 3; axis++) {
						lo[axis] = min[axis] + size[axis] * fractions[axis][index[axis]];
						hi[axis] = min[axis] + size[axis] * fractions[axis][index[axis] + 1];
					}
					String key = byPart ? part + "|" + i + "," + j + "," + k : String.valueOf(groups.size());
					groups.computeIfAbsent(key, name -> new ArrayList<>()).add(new Box(pose, lo, hi, min, max, sides));
				}
			}
		}
	}

	private static FrostShard piece(List<Box> boxes, Vec3 origin, Vec3 centre, Random random, Launch launch) {
		Vector3f middle = new Vector3f();
		List<Vector3f> corners = new ArrayList<>();
		List<int[]> faces = new ArrayList<>();
		List<float[]> uvs = new ArrayList<>();
		for (Box box : boxes) {
			int start = corners.size();
			float[][] local = new float[8][];
			for (int c = 0; c < 8; c++) {
				local[c] = new float[]{(c & 1) == 0 ? box.lo()[0] : box.hi()[0], (c & 2) == 0 ? box.lo()[1] : box.hi()[1],
						(c & 4) == 0 ? box.lo()[2] : box.hi()[2]};
				Vector3f corner = box.pose().transformPosition(local[c][0] * UNIT, local[c][1] * UNIT, local[c][2] * UNIT, new Vector3f());
				corners.add(corner);
				middle.add(corner);
			}
			for (int f = 0; f < 6; f++) {
				ModelPart.Polygon polygon = box.sides()[f];
				if (polygon == null) {
					continue;
				}
				int[] face = FrostShard.BOX_FACES[f];
				int[] shifted = new int[4];
				float[] uv = new float[8];
				for (int v = 0; v < 4; v++) {
					shifted[v] = face[v] + start;
					float[] uvAt = uvAt(polygon, f / 2, local[face[v]], box.min(), box.max());
					uv[v * 2] = uvAt[0];
					uv[v * 2 + 1] = uvAt[1];
				}
				faces.add(shifted);
				uvs.add(uv);
			}
		}
		if (faces.isEmpty()) {
			return null;
		}
		middle.div(corners.size());
		Vector3f[] points = new Vector3f[corners.size()];
		for (int i = 0; i < points.length; i++) {
			points[i] = new Vector3f(corners.get(i)).sub(middle);
		}
		Vec3 at = origin.add(middle.x, middle.y, middle.z);
		Vec3 out = at.subtract(centre);
		double horizontal = Math.sqrt(out.x * out.x + out.z * out.z);
		double angle = horizontal < 1.0E-3 ? random.nextDouble() * Math.PI * 2.0 : Math.atan2(out.z, out.x);
		double speed = launch.outMin() + random.nextDouble() * launch.outRange();
		Vec3 velocity = new Vec3(Math.cos(angle) * speed + (random.nextDouble() - 0.5) * 0.05,
				launch.upMin() + random.nextDouble() * launch.upRange(),
				Math.sin(angle) * speed + (random.nextDouble() - 0.5) * 0.05);
		return FrostShard.of(points, faces.toArray(new int[0][]), uvs.toArray(new float[0][]), at, velocity, random);
	}

	private static ModelPart.Polygon polygonAt(ModelPart.Cube cube, int axis, float value) {
		for (ModelPart.Polygon polygon : cube.polygons) {
			boolean flat = true;
			for (ModelPart.Vertex vertex : polygon.vertices()) {
				float coordinate = axis == 0 ? vertex.x() : axis == 1 ? vertex.y() : vertex.z();
				if (Math.abs(coordinate - value) > EPSILON) {
					flat = false;
					break;
				}
			}
			if (flat) {
				return polygon;
			}
		}
		return null;
	}

	private static float[] uvAt(ModelPart.Polygon polygon, int axis, float[] point, float[] min, float[] max) {
		int b = (axis + 1) % 3;
		int c = (axis + 2) % 3;
		float tb = fraction(point[b], min[b], max[b]);
		float tc = fraction(point[c], min[c], max[c]);
		float[][] corner = new float[4][];
		for (ModelPart.Vertex vertex : polygon.vertices()) {
			float[] position = {vertex.x(), vertex.y(), vertex.z()};
			int fb = fraction(position[b], min[b], max[b]) > 0.5F ? 1 : 0;
			int fc = fraction(position[c], min[c], max[c]) > 0.5F ? 1 : 0;
			corner[fb + fc * 2] = new float[]{vertex.u(), vertex.v()};
		}
		for (int i = 0; i < 4; i++) {
			if (corner[i] == null) {
				corner[i] = new float[]{polygon.vertices()[0].u(), polygon.vertices()[0].v()};
			}
		}
		float u = bilinear(tb, tc, corner[0][0], corner[1][0], corner[2][0], corner[3][0]);
		float v = bilinear(tb, tc, corner[0][1], corner[1][1], corner[2][1], corner[3][1]);
		return new float[]{u, v};
	}

	private static float fraction(float value, float min, float max) {
		return max - min < 1.0E-4F ? 0.0F : (value - min) / (max - min);
	}

	private static float bilinear(float tb, float tc, float c00, float c10, float c01, float c11) {
		float bottom = c00 + (c10 - c00) * tb;
		float top = c01 + (c11 - c01) * tb;
		return bottom + (top - bottom) * tc;
	}
}
