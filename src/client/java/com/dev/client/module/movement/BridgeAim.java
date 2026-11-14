package com.dev.client.module.movement;

import com.dev.client.module.MouseSteps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

import java.util.Random;

final class BridgeAim {
	private static final double MAX_RATE = 30.0;
	private static final float NEW_TURN = 1.5F;
	private static final double MIN_DETOUR_YAW = 1.0;
	private static final double MAX_DETOUR_YAW = 3.5;
	private static final double MIN_DETOUR_PITCH = 0.5;
	private static final double MAX_DETOUR_PITCH = 2.5;
	private static final long DETOUR_MILLIS = 250;
	private static final float REACHED = 0.5F;
	private static final float SETTLED = 2.0F;

	private final MouseSteps mouseSteps = new MouseSteps();
	private final Random random = new Random();

	private boolean active;
	private float targetYaw;
	private float targetPitch;
	private boolean detouring;
	private float detourYaw;
	private float detourPitch;
	private long detourUntil;
	private long lastFrameNanos;

	void target(float yaw, float pitch, double offsetChance) {
		boolean newTurn = !this.active || Math.abs(Mth.wrapDegrees(yaw - this.targetYaw)) > NEW_TURN
				|| Math.abs(pitch - this.targetPitch) > NEW_TURN;
		if (newTurn && this.random.nextDouble() < offsetChance) {
			this.detourYaw = yaw + (float) (randomSign() * Mth.lerp(this.random.nextDouble(), MIN_DETOUR_YAW, MAX_DETOUR_YAW));
			this.detourPitch = Mth.clamp(pitch + (float) (randomSign()
					* Mth.lerp(this.random.nextDouble(), MIN_DETOUR_PITCH, MAX_DETOUR_PITCH)), -90.0F, 90.0F);
			this.detourUntil = System.currentTimeMillis() + DETOUR_MILLIS;
			this.detouring = true;
		}
		this.active = true;
		this.targetYaw = yaw;
		this.targetPitch = Mth.clamp(pitch, -90.0F, 90.0F);
	}

	void clear() {
		this.active = false;
		this.detouring = false;
		this.lastFrameNanos = 0;
		this.mouseSteps.reset();
	}

	boolean isActive() {
		return this.active;
	}

	boolean settled(LocalPlayer player) {
		return Math.abs(Mth.wrapDegrees(this.targetYaw - player.getYRot())) < SETTLED
				&& Math.abs(this.targetPitch - player.getXRot()) < SETTLED;
	}

	void apply(Minecraft mc, LocalPlayer player, double speed) {
		long now = System.nanoTime();
		double frameTime = this.lastFrameNanos == 0 ? 0.0 : (now - this.lastFrameNanos) / 1.0E9;
		this.lastFrameNanos = now;
		if (!this.active) {
			return;
		}
		float yaw = this.detouring ? this.detourYaw : this.targetYaw;
		float pitch = this.detouring ? this.detourPitch : this.targetPitch;
		double yawDelta = Mth.wrapDegrees(yaw - player.getYRot());
		double pitchDelta = pitch - player.getXRot();
		if (this.detouring && (Math.abs(yawDelta) < REACHED && Math.abs(pitchDelta) < REACHED
				|| System.currentTimeMillis() > this.detourUntil)) {
			this.detouring = false;
		}
		double factor = 1.0 - Math.exp(-MAX_RATE * speed * Math.min(frameTime, 0.1));
		this.mouseSteps.turn(mc, player, yawDelta * factor, pitchDelta * factor);
	}

	private int randomSign() {
		return this.random.nextBoolean() ? 1 : -1;
	}
}
