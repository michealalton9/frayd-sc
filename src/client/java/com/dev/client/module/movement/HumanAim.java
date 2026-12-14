package com.dev.client.module.movement;

import com.dev.client.module.MouseSteps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

final class HumanAim {
	private static final double BASE_RATE = 9.0;
	private static final double MAX_DEGREES_PER_SECOND = 540.0;
	private static final double OVERSHOOT_TURN = 25.0;
	private static final double MIN_OVERSHOOT = 0.04;
	private static final double MAX_OVERSHOOT = 0.1;
	private static final double WANDER_YAW = 0.8;
	private static final double WANDER_PITCH = 0.5;
	private static final float SETTLED = 2.5F;

	private final MouseSteps mouseSteps = new MouseSteps();
	private final Random random = new Random();
	private final double phaseA = this.random.nextDouble() * 100.0;
	private final double phaseB = this.random.nextDouble() * 100.0;
	private boolean active;
	private boolean precise;
	private float yaw;
	private float pitch;
	private float overshootYaw;
	private float overshootPitch;
	private boolean overshooting;
	private double rateJitter = 1.0;
	private long lastFrameNanos;

	void look(LocalPlayer player, Vec3 at, boolean precise) {
		Vec3 eyes = player.getEyePosition();
		Vec3 delta = at.subtract(eyes);
		double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
		float yaw = (float) (Mth.atan2(delta.z, delta.x) * Mth.RAD_TO_DEG) - 90.0F;
		float pitch = (float) -(Mth.atan2(delta.y, horizontal) * Mth.RAD_TO_DEG);
		face(player, yaw, pitch, precise);
	}

	void face(LocalPlayer player, float yaw, float pitch, boolean precise) {
		pitch = Mth.clamp(pitch, -90.0F, 90.0F);
		double turn = Math.abs(Mth.wrapDegrees(yaw - this.yaw)) + Math.abs(pitch - this.pitch);
		if (!this.active || turn > OVERSHOOT_TURN) {
			double big = Math.abs(Mth.wrapDegrees(yaw - player.getYRot())) + Math.abs(pitch - player.getXRot());
			if (big > OVERSHOOT_TURN && this.random.nextFloat() < 0.6F) {
				double amount = Mth.lerp(this.random.nextDouble(), MIN_OVERSHOOT, MAX_OVERSHOOT);
				this.overshootYaw = yaw + (float) (Mth.wrapDegrees(yaw - player.getYRot()) * amount);
				this.overshootPitch = Mth.clamp(pitch + (float) ((pitch - player.getXRot()) * amount), -90.0F, 90.0F);
				this.overshooting = true;
			}
			this.rateJitter = 0.8 + this.random.nextDouble() * 0.45;
		}
		this.active = true;
		this.precise = precise;
		this.yaw = yaw;
		this.pitch = pitch;
	}

	void release() {
		this.active = false;
		this.overshooting = false;
		this.lastFrameNanos = 0L;
		this.mouseSteps.reset();
	}

	boolean isActive() {
		return this.active;
	}

	boolean settled(LocalPlayer player) {
		return this.active && !this.overshooting && Math.abs(Mth.wrapDegrees(this.yaw - player.getYRot())) < SETTLED
				&& Math.abs(this.pitch - player.getXRot()) < SETTLED;
	}

	float targetYaw() {
		return this.yaw;
	}

	void apply(Minecraft mc, LocalPlayer player, double speed) {
		long now = System.nanoTime();
		double frame = this.lastFrameNanos == 0L ? 0.0 : Math.min(0.1, (now - this.lastFrameNanos) / 1.0E9);
		this.lastFrameNanos = now;
		if (!this.active || frame <= 0.0) {
			return;
		}
		double seconds = now / 1.0E9;
		double wanderYaw = this.precise ? 0.0 : WANDER_YAW * (Math.sin(seconds * 0.9 + this.phaseA) + 0.5 * Math.sin(seconds * 2.3 + this.phaseB));
		double wanderPitch = this.precise ? 0.0 : WANDER_PITCH * Math.sin(seconds * 1.3 + this.phaseB);
		float goalYaw = this.overshooting ? this.overshootYaw : this.yaw + (float) wanderYaw;
		float goalPitch = this.overshooting ? this.overshootPitch : this.pitch + (float) wanderPitch;
		double yawDelta = Mth.wrapDegrees(goalYaw - player.getYRot());
		double pitchDelta = goalPitch - player.getXRot();
		if (this.overshooting && Math.abs(yawDelta) < 1.0 && Math.abs(pitchDelta) < 1.0) {
			this.overshooting = false;
		}
		double factor = 1.0 - Math.exp(-BASE_RATE * speed * this.rateJitter * frame);
		double stepYaw = yawDelta * factor;
		double stepPitch = pitchDelta * factor;
		double limit = MAX_DEGREES_PER_SECOND * speed * frame;
		double size = Math.hypot(stepYaw, stepPitch);
		if (size > limit) {
			stepYaw *= limit / size;
			stepPitch *= limit / size;
		}
		this.mouseSteps.turn(mc, player, stepYaw, stepPitch);
	}
}
