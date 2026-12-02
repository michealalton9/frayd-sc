package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

final class PianoShard {
	private static final double GRAVITY = 0.08;
	private static final double DRAG = 0.98;
	private static final double BOUNCE = 0.3;
	private static final double FRICTION = 0.7;
	private static final float SPIN_FRICTION = 0.7F;
	private static final double REST_SPEED = 0.01;
	private static final double MIN_HALF = 0.03;
	private static final double MAX_HALF = 0.25;

	private final PianoModel.Element element;
	private final float[] lo;
	private final float[] hi;
	private final Vector3f pivot;
	private final Quaternionf rotation;
	private final Quaternionf lastRotation;
	private final Vector3f spinAxis;
	private final double half;
	private float spin;
	private Vec3 position;
	private Vec3 lastPosition;
	private Vec3 velocity;
	private boolean resting;
	private int light;

	PianoShard(PianoModel.Element element, float[] lo, float[] hi, Vec3 position, Quaternionf rotation, Vec3 velocity, Random random) {
		this.element = element;
		this.lo = lo;
		this.hi = hi;
		this.pivot = new Vector3f((lo[0] + hi[0]) / 2.0F, (lo[1] + hi[1]) / 2.0F, (lo[2] + hi[2]) / 2.0F);
		this.rotation = new Quaternionf(rotation);
		this.lastRotation = new Quaternionf(rotation);
		this.position = this.lastPosition = position;
		this.velocity = velocity;
		this.spinAxis = new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F);
		if (this.spinAxis.lengthSquared() < 1.0E-4F) {
			this.spinAxis.set(0.0F, 1.0F, 0.0F);
		}
		this.spinAxis.normalize();
		this.spin = 0.1F + random.nextFloat() * 0.4F;
		float smallest = Math.min(hi[0] - lo[0], Math.min(hi[1] - lo[1], hi[2] - lo[2]));
		this.half = Math.clamp(smallest / 32.0, MIN_HALF, MAX_HALF);
	}

	static Vector3f center(float[] lo, float[] hi) {
		return new Vector3f((lo[0] + hi[0]) / 2.0F, (lo[1] + hi[1]) / 2.0F, (lo[2] + hi[2]) / 2.0F);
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

	void render(VertexConsumer consumer, PoseStack.Pose pose, Vec3 camera, float partialTick, int alpha, int texture) {
		Vector3f at = new Vector3f(
				(float) (this.lastPosition.x + (this.position.x - this.lastPosition.x) * partialTick - camera.x),
				(float) (this.lastPosition.y + (this.position.y - this.lastPosition.y) * partialTick - camera.y),
				(float) (this.lastPosition.z + (this.position.z - this.lastPosition.z) * partialTick - camera.z));
		Quaternionf rotation = new Quaternionf(this.lastRotation).slerp(this.rotation, partialTick);
		PianoModel.emit(consumer, pose, this.element, this.lo, this.hi, this.pivot, rotation, at, this.light, alpha, texture);
	}
}
