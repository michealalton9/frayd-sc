package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class EspShapes {
	private static final double FRAME_PADDING = 0.1;
	private static final double BAR_WIDTH = 0.08;
	private static final double BAR_GAP = 0.08;
	private static final int BAR_BACKGROUND = 0xB0000000;
	private static final double BAR_NUDGE = 0.01;

	private EspShapes() {
	}

	static void frame(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, AABB box, Vec3 right, int color) {
		frame(lines, pose, camera, box, right, color, WorldLines.LINE_WIDTH);
	}

	static void frame(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, AABB box, Vec3 right, int color, float width) {
		Vec3 bottom = new Vec3((box.minX + box.maxX) / 2.0, box.minY, (box.minZ + box.maxZ) / 2.0);
		Vec3 side = right.scale(box.getXsize() / 2.0 + FRAME_PADDING);
		Vec3 up = new Vec3(0.0, box.getYsize() + FRAME_PADDING, 0.0);
		Vec3 bottomLeft = bottom.subtract(side);
		Vec3 bottomRight = bottom.add(side);
		WorldLines.line(lines, pose, camera, bottomLeft, bottomRight, color, width);
		WorldLines.line(lines, pose, camera, bottomRight, bottomRight.add(up), color, width);
		WorldLines.line(lines, pose, camera, bottomRight.add(up), bottomLeft.add(up), color, width);
		WorldLines.line(lines, pose, camera, bottomLeft.add(up), bottomLeft, color, width);
	}

	static void frameFill(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, AABB box, Vec3 right, int color) {
		Vec3 bottom = new Vec3((box.minX + box.maxX) / 2.0, box.minY, (box.minZ + box.maxZ) / 2.0);
		Vec3 side = right.scale(box.getXsize() / 2.0 + FRAME_PADDING);
		Vec3 up = new Vec3(0.0, box.getYsize() + FRAME_PADDING, 0.0);
		Vec3 bottomLeft = bottom.subtract(side);
		Vec3 bottomRight = bottom.add(side);
		WorldLines.quad(quads, pose, camera, bottomLeft, bottomRight, bottomRight.add(up), bottomLeft.add(up), color);
	}

	static void healthBar(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, AABB box, Vec3 right, boolean flat, float health, int color) {
		double halfWidth = flat ? box.getXsize() / 2.0 + FRAME_PADDING : box.getXsize() / 2.0 * Math.sqrt(2.0);
		double top = box.getYsize() + (flat ? FRAME_PADDING : 0.0);
		Vec3 bottom = new Vec3((box.minX + box.maxX) / 2.0, box.minY, (box.minZ + box.maxZ) / 2.0);
		Vec3 outer = bottom.subtract(right.scale(halfWidth + BAR_GAP + BAR_WIDTH));
		Vec3 inner = bottom.subtract(right.scale(halfWidth + BAR_GAP));
		bar(quads, pose, camera, outer, inner, top, BAR_BACKGROUND);

		Vec3 toCamera = new Vec3(camera.x - bottom.x, 0.0, camera.z - bottom.z);
		Vec3 nudge = toCamera.lengthSqr() < 1.0E-6 ? Vec3.ZERO : toCamera.normalize().scale(BAR_NUDGE);
		bar(quads, pose, camera, outer.add(nudge), inner.add(nudge), top * health, color);
	}

	static Vec3 sideways(AABB box, Vec3 camera) {
		double dx = (box.minX + box.maxX) / 2.0 - camera.x;
		double dz = (box.minZ + box.maxZ) / 2.0 - camera.z;
		double length = Math.sqrt(dx * dx + dz * dz);
		return length < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(-dz / length, 0.0, dx / length);
	}

	private static void bar(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, Vec3 outer, Vec3 inner, double height, int color) {
		Vec3 up = new Vec3(0.0, height, 0.0);
		WorldLines.quad(quads, pose, camera, outer, inner, inner.add(up), outer.add(up), color);
	}
}
