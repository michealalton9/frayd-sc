package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class GlowFx {
	static final float[] GLOW = {0.0F, 0.0F, 0.5F, 0.5F};
	static final float[] FLARE = {0.5F, 0.0F, 1.0F, 0.5F};
	static final float[] RING = {0.0F, 0.5F, 0.5F, 1.0F};
	static final float[] SOFT_RING = {0.5F, 0.5F, 1.0F, 1.0F};
	private static final float SOLID_U = (GLOW[0] + GLOW[2]) / 2.0F;
	private static final float SOLID_V = (GLOW[1] + GLOW[3]) / 2.0F;

	private final VertexConsumer consumer;
	private final PoseStack.Pose pose = WorldBuffers.pose();
	private final Quaternionf view;

	GlowFx(VertexConsumer consumer, Quaternionf view) {
		this.consumer = consumer;
		this.view = view;
	}

	static int argb(float alpha, int red, int green, int blue) {
		int a = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
		return a << 24 | red << 16 | green << 8 | blue;
	}

	void ribbon(Vector3f[] points, float[] widths, float scale, float[] alphas, int color) {
		strip(points, widths, scale, alphas, color, GLOW[0], GLOW[2], 0.0F, SOLID_V);
	}

	void stream(Vector3f[] points, float[] widths, float scale, float blocksPerTile, float offset, int color) {
		strip(points, widths, scale, null, color, 0.0F, 1.0F, blocksPerTile, offset);
	}

	void line(Vector3f from, Vector3f to, float width, int color) {
		ribbon(new Vector3f[]{from, to}, new float[]{width, width}, 1.0F, null, color);
	}

	void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
		vertex(a, SOLID_U, SOLID_V, color);
		vertex(b, SOLID_U, SOLID_V, color);
		vertex(c, SOLID_U, SOLID_V, color);
		vertex(d, SOLID_U, SOLID_V, color);
	}

	private void strip(Vector3f[] points, float[] widths, float scale, float[] alphas, int color, float u0, float u1,
			float blocksPerTile, float offset) {
		int count = points.length;
		if (count < 2) {
			return;
		}
		Vector3f[] sides = new Vector3f[count];
		float[] vs = new float[count];
		float travelled = 0.0F;
		for (int i = 0; i < count; i++) {
			Vector3f tangent = new Vector3f(points[Math.min(count - 1, i + 1)]).sub(points[Math.max(0, i - 1)]);
			Vector3f side = new Vector3f(tangent).cross(points[i]);
			if (side.lengthSquared() < 1.0E-8F) {
				side = new Vector3f(tangent).cross(0.0F, 1.0F, 0.0F);
				if (side.lengthSquared() < 1.0E-8F) {
					side.set(1.0F, 0.0F, 0.0F);
				}
			}
			sides[i] = side.normalize().mul(widths[i] * scale * 0.5F);
			if (i > 0) {
				travelled += points[i].distance(points[i - 1]);
			}
			vs[i] = blocksPerTile <= 0.0F ? offset : offset + travelled / blocksPerTile;
		}
		int baseAlpha = color >>> 24;
		int rgb = color & 0xFFFFFF;
		for (int i = 0; i < count - 1; i++) {
			int a = alphas == null ? color : Math.round(baseAlpha * Mth.clamp(alphas[i], 0.0F, 1.0F)) << 24 | rgb;
			int b = alphas == null ? color : Math.round(baseAlpha * Mth.clamp(alphas[i + 1], 0.0F, 1.0F)) << 24 | rgb;
			vertex(new Vector3f(points[i]).sub(sides[i]), u0, vs[i], a);
			vertex(new Vector3f(points[i]).add(sides[i]), u1, vs[i], a);
			vertex(new Vector3f(points[i + 1]).add(sides[i + 1]), u1, vs[i + 1], b);
			vertex(new Vector3f(points[i + 1]).sub(sides[i + 1]), u0, vs[i + 1], b);
		}
	}

	void billboard(Vector3f center, float radius, float angle, float[] sprite, int color) {
		Vector3f right = this.view.transform(new Vector3f(1.0F, 0.0F, 0.0F));
		Vector3f up = this.view.transform(new Vector3f(0.0F, 1.0F, 0.0F));
		plane(center, right, up, radius, angle, sprite, color);
	}

	void plane(Vector3f center, Vector3f right, Vector3f up, float radius, float angle, float[] sprite, int color) {
		if (radius <= 0.0F || color >>> 24 == 0) {
			return;
		}
		float cos = Mth.cos(angle) * radius;
		float sin = Mth.sin(angle) * radius;
		Vector3f a = new Vector3f(right).mul(cos).add(new Vector3f(up).mul(sin));
		Vector3f b = new Vector3f(up).mul(cos).sub(new Vector3f(right).mul(sin));
		vertex(new Vector3f(center).sub(a).sub(b), sprite[0], sprite[3], color);
		vertex(new Vector3f(center).add(a).sub(b), sprite[2], sprite[3], color);
		vertex(new Vector3f(center).add(a).add(b), sprite[2], sprite[1], color);
		vertex(new Vector3f(center).sub(a).add(b), sprite[0], sprite[1], color);
	}

	private void vertex(Vector3f point, float u, float v, int color) {
		this.consumer.addVertex(this.pose, point.x, point.y, point.z).setUv(u, v).setColor(color);
	}
}
