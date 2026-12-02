package com.dev.client.module.render;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.Random;

final class IceCrystal {
	static final int SIDES = 6;
	private static final float TOP_TAPER = 0.9F;
	private static final float SURFACE_LIFT = 0.006F;

	final Vector3f base;
	final Vector3f axis;
	final float radius;
	final float length;
	private final Vector3f across;
	private final Vector3f depth;
	private final float tip;
	private final float start;
	private final float duration;
	private final float twist;
	private final float[] jitter = new float[SIDES];
	private final Vector3f apexShift;

	IceCrystal(Vector3f base, Vector3f axis, float radius, float length, float tip, float start, float duration, Random random, float roughness) {
		this.base = base;
		this.axis = new Vector3f(axis).normalize();
		this.radius = radius;
		this.length = length;
		this.tip = tip;
		this.start = start;
		this.duration = duration;
		Vector3f reference = Math.abs(this.axis.z) < 0.9F ? new Vector3f(0.0F, 0.0F, 1.0F) : new Vector3f(1.0F, 0.0F, 0.0F);
		this.across = new Vector3f(this.axis).cross(reference).normalize();
		this.depth = new Vector3f(this.axis).cross(this.across).normalize();
		this.twist = random.nextFloat() * Mth.TWO_PI;
		for (int i = 0; i < SIDES; i++) {
			this.jitter[i] = 1.0F + (random.nextFloat() - 0.5F) * 2.0F * roughness;
		}
		this.apexShift = new Vector3f(this.across).mul((random.nextFloat() - 0.5F) * radius * 0.5F)
				.add(new Vector3f(this.depth).mul((random.nextFloat() - 0.5F) * radius * 0.5F));
	}

	float growth(float time) {
		float k = (time - this.start) / this.duration;
		if (k <= 0.0F) {
			return 0.0F;
		}
		if (k >= 1.0F) {
			return 1.0F;
		}
		float c1 = 1.70158F;
		float x = k - 1.0F;
		return 1.0F + (c1 + 1.0F) * x * x * x + c1 * x * x;
	}

	private Vector3f ring(int side, float scale, float along) {
		float angle = this.twist + side * Mth.TWO_PI / SIDES;
		float r = this.radius * this.jitter[side % SIDES] * scale;
		return new Vector3f(this.base).add(new Vector3f(this.axis).mul(along))
				.add(new Vector3f(this.across).mul(Mth.cos(angle) * r))
				.add(new Vector3f(this.depth).mul(Mth.sin(angle) * r));
	}

	private Vector3f[] shape(float g) {
		float width = 0.3F + 0.7F * Math.min(1.0F, g);
		float height = this.length * g;
		Vector3f[] points = new Vector3f[SIDES * 2 + 1];
		for (int i = 0; i < SIDES; i++) {
			points[i] = ring(i, width, 0.0F);
			points[SIDES + i] = ring(i, width * TOP_TAPER, height);
		}
		points[SIDES * 2] = new Vector3f(this.base).add(new Vector3f(this.axis).mul(height + this.tip * g))
				.add(new Vector3f(this.apexShift).mul(g));
		return points;
	}

	Vector3f apex(float time) {
		return shape(Math.max(0.0F, growth(time)))[SIDES * 2];
	}

	void draw(GlowFx faces, GlowFx edges, Vector3f at, float time, float alpha, float brightness, float charge) {
		float g = growth(time);
		if (g <= 0.001F) {
			return;
		}
		Vector3f[] points = shape(g);
		for (Vector3f point : points) {
			point.add(at);
		}
		Vector3f apex = points[SIDES * 2];
		int edge = GlowFx.argb(Math.min(1.0F, (0.65F + 0.35F * charge) * alpha * brightness), 215, 240, 255);
		for (int i = 0; i < SIDES; i++) {
			int next = (i + 1) % SIDES;
			Vector3f bottom = points[i];
			Vector3f bottomNext = points[next];
			Vector3f top = points[SIDES + i];
			Vector3f topNext = points[SIDES + next];
			FrostShard.iceFace(faces, bottom, bottomNext, topNext, top, alpha, brightness);
			FrostShard.iceFace(faces, top, topNext, apex, apex, alpha, brightness);
			edges.line(bottom, top, 0.035F, edge);
			edges.line(top, topNext, 0.035F, edge);
			edges.line(top, apex, 0.035F, edge);
		}
	}

	Vector3f surface(int side, float across, float height) {
		int face = Math.floorMod(side, SIDES);
		float along = Mth.clamp(height, 0.0F, 1.0F) * this.length;
		float taper = Mth.lerp(Mth.clamp(height, 0.0F, 1.0F), 1.0F, TOP_TAPER);
		Vector3f from = ring(face, taper, along);
		Vector3f to = ring(face + 1, taper, along);
		Vector3f point = from.lerp(to, Mth.clamp(across, 0.0F, 1.0F));
		Vector3f centre = new Vector3f(this.base).add(new Vector3f(this.axis).mul(along));
		Vector3f out = new Vector3f(point).sub(centre);
		if (out.lengthSquared() > 1.0E-8F) {
			point.add(out.normalize().mul(SURFACE_LIFT));
		}
		return point;
	}

	float faceWidth() {
		return 2.0F * this.radius * Mth.sin(Mth.PI / SIDES);
	}

	Vector3f inside(Random random) {
		float along = random.nextFloat() * (this.length + this.tip * 0.5F);
		float angle = random.nextFloat() * Mth.TWO_PI;
		float r = this.radius * (float) Math.sqrt(random.nextFloat()) * 0.85F;
		return new Vector3f(this.base).add(new Vector3f(this.axis).mul(along))
				.add(new Vector3f(this.across).mul(Mth.cos(angle) * r))
				.add(new Vector3f(this.depth).mul(Mth.sin(angle) * r));
	}
}
