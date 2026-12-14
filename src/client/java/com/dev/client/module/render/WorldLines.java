package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class WorldLines {
	static final float LINE_WIDTH = 2.0F;

	private WorldLines() {
	}

	public static void box(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, AABB box, int color) {
		box(lines, pose, camera, box, color, LINE_WIDTH);
	}

	public static void box(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, AABB box, int color, float width) {
		Vec3[] corners = corners(box);
		for (int i = 0; i < 8; i++) {
			for (int bit = 1; bit < 8; bit <<= 1) {
				if ((i & bit) == 0) {
					line(lines, pose, camera, corners[i], corners[i | bit], color, width);
				}
			}
		}
	}

	public static void filledBox(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, AABB box, int color) {
		Vec3[] c = corners(box);
		quad(quads, pose, camera, c[0], c[1], c[5], c[4], color);
		quad(quads, pose, camera, c[2], c[6], c[7], c[3], color);
		quad(quads, pose, camera, c[0], c[2], c[3], c[1], color);
		quad(quads, pose, camera, c[4], c[5], c[7], c[6], color);
		quad(quads, pose, camera, c[0], c[4], c[6], c[2], color);
		quad(quads, pose, camera, c[1], c[3], c[7], c[5], color);
	}

	public static void segment(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, Vec3 from, Vec3 to, int color) {
		line(lines, pose, camera, from, to, color);
	}

	public static void segment(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, Vec3 from, Vec3 to, int color, float width) {
		line(lines, pose, camera, from, to, color, width);
	}

	static void line(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, Vec3 from, Vec3 to, int color) {
		line(lines, pose, camera, from, to, color, LINE_WIDTH);
	}

	static void line(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, Vec3 from, Vec3 to, int color, float width) {
		lineRelative(lines, pose, from.subtract(camera), to.subtract(camera), color, width);
	}

	static void lineRelative(VertexConsumer lines, PoseStack.Pose pose, Vec3 from, Vec3 to, int color, float width) {
		float x1 = (float) from.x;
		float y1 = (float) from.y;
		float z1 = (float) from.z;
		float x2 = (float) to.x;
		float y2 = (float) to.y;
		float z2 = (float) to.z;
		Vector3f normal = new Vector3f(x2 - x1, y2 - y1, z2 - z1);
		if (normal.lengthSquared() < 1.0E-8F) {
			return;
		}
		normal.normalize();
		lines.addVertex(pose, x1, y1, z1).setColor(color).setNormal(pose, normal).setLineWidth(width);
		lines.addVertex(pose, x2, y2, z2).setColor(color).setNormal(pose, normal).setLineWidth(width);
	}

	static void quad(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
		for (Vec3 corner : new Vec3[]{a, b, c, d}) {
			quads.addVertex(pose, (float) (corner.x - camera.x), (float) (corner.y - camera.y), (float) (corner.z - camera.z)).setColor(color);
		}
	}

	private static Vec3[] corners(AABB box) {
		Vec3[] corners = new Vec3[8];
		for (int i = 0; i < 8; i++) {
			corners[i] = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
		}
		return corners;
	}
}
