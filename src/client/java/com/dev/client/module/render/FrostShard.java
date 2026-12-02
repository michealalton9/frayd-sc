package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

final class FrostShard {
	static final int[][] BOX_FACES = {{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
	private static final int[][] OCTAHEDRON = {{0, 2, 4, 4}, {2, 1, 4, 4}, {1, 3, 4, 4}, {3, 0, 4, 4},
			{2, 0, 5, 5}, {1, 2, 5, 5}, {3, 1, 5, 5}, {0, 3, 5, 5}};
	private static final double GRAVITY = 0.06;
	private static final double DRAG = 0.98;
	private static final double BOUNCE = 0.3;
	private static final double FRICTION = 0.7;
	private static final double REST_SPEED = 0.01;
	private static final float SPIN_FRICTION = 0.7F;
	private static final Vector3f LIGHT = new Vector3f(0.35F, 0.85F, 0.4F).normalize();
	private static final int ICE_RED = 150;
	private static final int ICE_GREEN = 205;
	private static final int ICE_BLUE = 255;

	private final Vector3f[] points;
	private final int[][] faces;
	private final float[][] uvs;
	private final Vector3f spinAxis;
	private final double half;
	private final Quaternionf rotation = new Quaternionf();
	private final Quaternionf lastRotation = new Quaternionf();
	private float spin;
	private Vec3 position;
	private Vec3 lastPosition;
	private Vec3 velocity;
	private boolean resting;
	private int light = LightTexture.FULL_BRIGHT;

	private FrostShard(Vector3f[] points, int[][] faces, float[][] uvs, Vec3 position, Vec3 velocity, Random random) {
		this.points = points;
		this.faces = new int[faces.length][];
		this.uvs = uvs == null ? null : new float[faces.length][];
		float extent = 0.0F;
		for (Vector3f point : points) {
			extent = Math.max(extent, point.length());
		}
		for (int f = 0; f < faces.length; f++) {
			int[] face = faces[f].clone();
			float[] uv = uvs == null || uvs[f] == null ? null : uvs[f].clone();
			Vector3f a = points[face[0]];
			Vector3f normal = new Vector3f(points[face[1]]).sub(a).cross(new Vector3f(points[face[2]]).sub(a));
			Vector3f centre = new Vector3f(a).add(points[face[1]]).add(points[face[2]]);
			if (normal.dot(centre) < 0.0F) {
				reverse(face, uv);
			}
			this.faces[f] = face;
			if (this.uvs != null) {
				this.uvs[f] = uv;
			}
		}
		this.position = this.lastPosition = position;
		this.velocity = velocity;
		this.spinAxis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F);
		if (this.spinAxis.lengthSquared() < 1.0E-4F) {
			this.spinAxis.set(0.0F, 1.0F, 0.0F);
		}
		this.spinAxis.normalize();
		this.spin = 0.1F + random.nextFloat() * 0.4F;
		this.half = Math.clamp(extent * 0.45, 0.03, 0.15);
	}

	private static void reverse(int[] face, float[] uv) {
		for (int i = 0, j = face.length - 1; i < j; i++, j--) {
			int index = face[i];
			face[i] = face[j];
			face[j] = index;
			if (uv != null) {
				for (int k = 0; k < 2; k++) {
					float value = uv[i * 2 + k];
					uv[i * 2 + k] = uv[j * 2 + k];
					uv[j * 2 + k] = value;
				}
			}
		}
	}

	static FrostShard ice(Vec3 position, float size, Vec3 velocity, Random random) {
		Vector3f stretch = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F);
		if (stretch.lengthSquared() < 1.0E-4F) {
			stretch.set(0.0F, 1.0F, 0.0F);
		}
		stretch.normalize();
		Vector3f[] points = new Vector3f[6];
		for (int i = 0; i < 6; i++) {
			float length = size * (0.45F + random.nextFloat() * 0.55F) * ((i & 1) == 0 ? 1.0F : -1.0F);
			Vector3f point = new Vector3f(i / 2 == 0 ? length : 0.0F, i / 2 == 1 ? length : 0.0F, i / 2 == 2 ? length : 0.0F);
			points[i] = point.add(new Vector3f(stretch).mul(point.dot(stretch) * 0.9F));
		}
		return new FrostShard(points, OCTAHEDRON, null, position, velocity, random);
	}

	static FrostShard of(Vector3f[] points, int[][] faces, float[][] uvs, Vec3 position, Vec3 velocity, Random random) {
		return new FrostShard(points, faces, uvs, position, velocity, random);
	}

	void tick(ClientLevel level) {
		this.lastPosition = this.position;
		this.lastRotation.set(this.rotation);
		this.light = LevelRenderer.getLightColor(level, BlockPos.containing(this.position));
		if (this.resting) {
			return;
		}
		this.velocity = new Vec3(this.velocity.x * DRAG, (this.velocity.y - GRAVITY) * DRAG, this.velocity.z * DRAG);
		AABB box = new AABB(this.position.x - this.half, this.position.y - this.half, this.position.z - this.half,
				this.position.x + this.half, this.position.y + this.half, this.position.z + this.half);
		Vec3 allowed = Entity.collideBoundingBox(null, this.velocity, box, level, List.of());
		this.position = this.position.add(allowed);
		double vx = allowed.x != this.velocity.x ? -this.velocity.x * BOUNCE : this.velocity.x;
		double vy = this.velocity.y;
		double vz = allowed.z != this.velocity.z ? -this.velocity.z * BOUNCE : this.velocity.z;
		boolean grounded = allowed.y != this.velocity.y && this.velocity.y < 0.0;
		if (allowed.y != this.velocity.y) {
			vy = Math.abs(vy) > 0.1 ? -vy * BOUNCE : 0.0;
		}
		if (grounded) {
			vx *= FRICTION;
			vz *= FRICTION;
			this.spin *= SPIN_FRICTION;
		}
		this.velocity = new Vec3(vx, vy, vz);
		if (this.spin > 1.0E-3F) {
			this.rotation.premul(new Quaternionf().rotationAxis(this.spin, this.spinAxis));
		}
		if (grounded && this.velocity.lengthSqr() < REST_SPEED * REST_SPEED) {
			this.velocity = Vec3.ZERO;
			this.resting = true;
		}
	}

	boolean tooFar(Vec3 point, double distance) {
		return this.position.distanceToSqr(point) > distance * distance;
	}

	private Vector3f[] placed(Vec3 camera, float partialTick) {
		Vector3f centre = new Vector3f(
				(float) (Mth.lerp(partialTick, this.lastPosition.x, this.position.x) - camera.x),
				(float) (Mth.lerp(partialTick, this.lastPosition.y, this.position.y) - camera.y),
				(float) (Mth.lerp(partialTick, this.lastPosition.z, this.position.z) - camera.z));
		Quaternionf turn = new Quaternionf(this.lastRotation).slerp(this.rotation, partialTick);
		Vector3f[] placed = new Vector3f[this.points.length];
		for (int i = 0; i < placed.length; i++) {
			placed[i] = turn.transform(new Vector3f(this.points[i])).add(centre);
		}
		return placed;
	}

	void renderIce(GlowFx faces, GlowFx edges, Vec3 camera, float partialTick, float alpha, float brightness) {
		Vector3f[] placed = placed(camera, partialTick);
		int edge = GlowFx.argb(0.35F * alpha * brightness, 215, 240, 255);
		for (int[] face : this.faces) {
			iceFace(faces, placed[face[0]], placed[face[1]], placed[face[2]], placed[face[3]], alpha, brightness);
			for (int i = 0; i < 4; i++) {
				int next = face[(i + 1) % 4];
				if (face[i] != next) {
					edges.line(placed[face[i]], placed[next], 0.012F, edge);
				}
			}
		}
	}

	void renderSkin(VertexConsumer consumer, PoseStack.Pose pose, Vec3 camera, float partialTick, int color) {
		if (this.uvs == null) {
			return;
		}
		Vector3f[] placed = placed(camera, partialTick);
		Vector3f normal = new Vector3f();
		for (int f = 0; f < this.faces.length; f++) {
			float[] uv = this.uvs[f];
			if (uv == null) {
				continue;
			}
			int[] face = this.faces[f];
			Vector3f a = placed[face[0]];
			new Vector3f(placed[face[1]]).sub(a).cross(new Vector3f(placed[face[2]]).sub(a), normal).normalize();
			for (int i = 0; i < 4; i++) {
				Vector3f point = placed[face[i]];
				consumer.addVertex(pose, point.x, point.y, point.z)
						.setColor(color)
						.setUv(uv[i * 2], uv[i * 2 + 1])
						.setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(this.light)
						.setNormal(pose, normal.x, normal.y, normal.z);
			}
		}
	}

	static void iceFace(GlowFx fx, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float alpha, float brightness) {
		Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
		if (normal.lengthSquared() < 1.0E-12F) {
			normal = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(a));
			if (normal.lengthSquared() < 1.0E-12F) {
				return;
			}
		}
		normal.normalize();
		Vector3f centre = new Vector3f(a).add(b).add(c).add(d).mul(0.25F);
		float facing = centre.lengthSquared() < 1.0E-8F ? 1.0F : Math.abs(normal.dot(new Vector3f(centre).normalize()));
		float fresnel = 1.0F - facing;
		float shade = (0.62F + 0.38F * Math.abs(normal.dot(LIGHT))) * brightness;
		float white = 0.3F * fresnel;
		int red = Math.round(Mth.lerp(white, ICE_RED, 255) * shade);
		int green = Math.round(Mth.lerp(white, ICE_GREEN, 255) * shade);
		int blue = Math.round(Mth.lerp(white, ICE_BLUE, 255) * shade);
		int color = GlowFx.argb(alpha * (0.36F + 0.46F * fresnel * fresnel), Math.min(255, red), Math.min(255, green), Math.min(255, blue));
		fx.quad(a, b, c, d, color);
	}
}
