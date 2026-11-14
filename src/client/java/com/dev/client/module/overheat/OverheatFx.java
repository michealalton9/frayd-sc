package com.dev.client.module.overheat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class OverheatFx {
	private static final int DASH_FX_IN_TICKS = 1;
	private static final int DASH_FX_OUT_TICKS = 6;
	private static final int DASH_FX_TOTAL = DASH_FX_IN_TICKS + DASH_FX_OUT_TICKS;
	private static final int DASH_FX_MAX = 8;
	private static final float DASH_FOV_KICK = 10.0F;
	private static final float DASH_FX_SCALE_MAX = 1.5F;
	private static final int HUD_FADE_TICKS = 20;

	private static final float SLIDE_FOV_KICK = 12.0F;
	private static final float SLIDE_FOV_LERP = 0.25F;

	private static final float WALL_ANCHOR_LERP = 0.2F;
	private static final float ARM_STICK_DEADZONE = 12.0F;
	private static final float ARM_STICK_RELEASE = 0.7F;
	private static final float CAM_PUNCH_STIFFNESS = 0.4F;
	private static final float CAM_PUNCH_DAMPING = 0.5F;

	private static final float HUD_SWAY_ACCEL_GAIN = 4.913F;
	private static final float HUD_SWAY_FORWARD_GAIN = 2.4565F;
	private static final float HUD_SWAY_VERT_DEADZONE = 0.15F;
	private static final float HUD_SWAY_STIFFNESS = 0.16F;
	private static final float HUD_SWAY_DAMPING = 0.30F;
	private static final float HUD_SWAY_MAX = 12.0F;
	private static final float HUD_SWAY_KNEE = 9.0F;
	private static final float HUD_SWAY_LIMIT = HUD_SWAY_MAX * 4.0F;
	private static final float HUD_SWAY_IMPULSE_MAX = 3.685F;

	private float viewRoll;
	private float prevViewRoll;
	private float rollPunch;
	private float prevRollPunch;
	private float rollPunchVel;
	private float pitchPunch;
	private float prevPitchPunch;
	private float pitchPunchVel;

	private float hudSwayX;
	private float hudSwayY;
	private float prevHudSwayX;
	private float prevHudSwayY;
	private float hudSwayVelX;
	private float hudSwayVelY;
	private Vec3 swayLastVel = Vec3.ZERO;
	private boolean swayPrimed;

	private final int[] dashFxAge = new int[DASH_FX_MAX];
	private int dashFxCount;
	private float hudFade;
	private float prevHudFade;

	private float slideFov;
	private float prevSlideFov;

	private float wallAnchorYaw;
	private float wallAnchorBlend;
	private float prevWallAnchorBlend;
	private boolean wallAnimActive;
	private boolean wallSidePositive;

	private float armStickYawOff;
	private float armStickPitchOff;
	private float prevArmStickYawOff;
	private float prevArmStickPitchOff;
	private float armStickLastYaw;
	private float armStickLastPitch;
	private boolean armStickPrimed;

	void reset() {
		this.viewRoll = 0.0F;
		this.prevViewRoll = 0.0F;
		this.rollPunch = 0.0F;
		this.prevRollPunch = 0.0F;
		this.rollPunchVel = 0.0F;
		this.pitchPunch = 0.0F;
		this.prevPitchPunch = 0.0F;
		this.pitchPunchVel = 0.0F;
		this.hudSwayX = 0.0F;
		this.hudSwayY = 0.0F;
		this.prevHudSwayX = 0.0F;
		this.prevHudSwayY = 0.0F;
		this.hudSwayVelX = 0.0F;
		this.hudSwayVelY = 0.0F;
		this.swayPrimed = false;
		this.dashFxCount = 0;
		this.slideFov = 0.0F;
		this.prevSlideFov = 0.0F;
		this.wallAnchorBlend = 0.0F;
		this.prevWallAnchorBlend = 0.0F;
		this.wallAnimActive = false;
		this.armStickYawOff = 0.0F;
		this.armStickPitchOff = 0.0F;
		this.prevArmStickYawOff = 0.0F;
		this.prevArmStickPitchOff = 0.0F;
		this.armStickPrimed = false;
	}

	void tickHud(boolean shown) {
		this.prevHudFade = this.hudFade;
		this.hudFade = Mth.clamp(this.hudFade + (shown ? 1.0F : -1.0F) / HUD_FADE_TICKS, 0.0F, 1.0F);
	}

	void tick(LocalPlayer player, boolean sliding) {
		tickDashFx();
		tickCameraPunch();
		this.prevSlideFov = this.slideFov;
		this.slideFov += ((sliding ? 1.0F : 0.0F) - this.slideFov) * SLIDE_FOV_LERP;
		tickHudSway(player);
	}

	void tilt(float target, float lerp) {
		this.prevViewRoll = this.viewRoll;
		this.viewRoll += (target - this.viewRoll) * lerp;
	}

	float currentRoll() {
		return this.viewRoll;
	}

	void addPitchPunch(float impulse) {
		this.pitchPunchVel += impulse;
	}

	void addRollPunch(float impulse) {
		this.rollPunchVel += impulse;
	}

	void addDashFx() {
		if (this.dashFxCount < DASH_FX_MAX) {
			this.dashFxAge[this.dashFxCount++] = 0;
		} else {
			System.arraycopy(this.dashFxAge, 1, this.dashFxAge, 0, DASH_FX_MAX - 1);
			this.dashFxAge[DASH_FX_MAX - 1] = 0;
		}
	}

	void setWallAnim(boolean active) {
		this.wallAnimActive = active;
	}

	void setWallSide(boolean positive) {
		this.wallSidePositive = positive;
	}

	void setWallAnchorYaw(float yaw) {
		this.wallAnchorYaw = yaw;
	}

	void updateWallAnchor(LocalPlayer player, boolean wallRunning) {
		this.prevWallAnchorBlend = this.wallAnchorBlend;
		this.wallAnchorBlend += ((wallRunning ? 1.0F : 0.0F) - this.wallAnchorBlend) * WALL_ANCHOR_LERP;
		updateArmStick(player);
	}

	boolean wallAnimActive() {
		return this.wallAnimActive;
	}

	boolean wallSidePositive() {
		return this.wallSidePositive;
	}

	float wallAnchorYaw() {
		return this.wallAnchorYaw;
	}

	float wallAnchorBlend() {
		return lerp(this.prevWallAnchorBlend, this.wallAnchorBlend);
	}

	float armStickYaw() {
		return lerp(this.prevArmStickYawOff, this.armStickYawOff);
	}

	float armStickPitch() {
		return lerp(this.prevArmStickPitchOff, this.armStickPitchOff);
	}

	float viewRoll() {
		return lerp(this.prevViewRoll, this.viewRoll) + lerp(this.prevRollPunch, this.rollPunch);
	}

	float pitchPunch() {
		return lerp(this.prevPitchPunch, this.pitchPunch);
	}

	float fovOffset() {
		return Math.min(dashFxSum(), 1.0F) * DASH_FOV_KICK + lerp(this.prevSlideFov, this.slideFov) * SLIDE_FOV_KICK;
	}

	float dashOverlayAlpha() {
		return Math.min(dashFxSum(), 1.0F);
	}

	float dashOverlayScale() {
		return 1.0F + (DASH_FX_SCALE_MAX - 1.0F) * dashFxOutProgress();
	}

	float hudAlpha() {
		return lerp(this.prevHudFade, this.hudFade);
	}

	float hudSwayX() {
		return softLimit(lerp(this.prevHudSwayX, this.hudSwayX));
	}

	float hudSwayY() {
		return softLimit(lerp(this.prevHudSwayY, this.hudSwayY));
	}

	static float partialTick() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	private static float lerp(float previous, float current) {
		return previous + (current - previous) * partialTick();
	}

	private void updateArmStick(LocalPlayer player) {
		float yaw = player.getYRot();
		float pitch = player.getXRot();
		if (!this.armStickPrimed) {
			this.armStickPrimed = true;
			this.armStickLastYaw = yaw;
			this.armStickLastPitch = pitch;
		}
		float dYaw = Mth.wrapDegrees(yaw - this.armStickLastYaw);
		float dPitch = pitch - this.armStickLastPitch;
		this.armStickLastYaw = yaw;
		this.armStickLastPitch = pitch;
		this.prevArmStickYawOff = this.armStickYawOff;
		this.prevArmStickPitchOff = this.armStickPitchOff;
		if (this.wallAnimActive) {
			this.armStickYawOff = Mth.clamp(this.armStickYawOff - dYaw, -ARM_STICK_DEADZONE, ARM_STICK_DEADZONE);
			this.armStickPitchOff = Mth.clamp(this.armStickPitchOff - dPitch, -ARM_STICK_DEADZONE, ARM_STICK_DEADZONE);
		} else {
			this.armStickYawOff *= ARM_STICK_RELEASE;
			this.armStickPitchOff *= ARM_STICK_RELEASE;
		}
	}

	private void tickCameraPunch() {
		this.prevRollPunch = this.rollPunch;
		this.rollPunchVel += -CAM_PUNCH_STIFFNESS * this.rollPunch - CAM_PUNCH_DAMPING * this.rollPunchVel;
		this.rollPunch += this.rollPunchVel;
		this.prevPitchPunch = this.pitchPunch;
		this.pitchPunchVel += -CAM_PUNCH_STIFFNESS * this.pitchPunch - CAM_PUNCH_DAMPING * this.pitchPunchVel;
		this.pitchPunch += this.pitchPunchVel;
	}

	private void tickHudSway(LocalPlayer player) {
		Vec3 vel = player.getDeltaMovement();
		if (!this.swayPrimed) {
			this.swayPrimed = true;
			this.swayLastVel = vel;
		}
		Vec3 accel = vel.subtract(this.swayLastVel);
		this.swayLastVel = vel;
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		float sin = Mth.sin(yawRad);
		float cos = Mth.cos(yawRad);
		float accelRight = (float) (accel.x * -cos + accel.z * -sin);
		float accelFwd = (float) (accel.x * -sin + accel.z * cos);
		float accelUp = deadzone((float) accel.y, HUD_SWAY_VERT_DEADZONE);
		float pushX = -accelRight * HUD_SWAY_ACCEL_GAIN;
		float pushY = accelUp * HUD_SWAY_ACCEL_GAIN + accelFwd * HUD_SWAY_FORWARD_GAIN;
		this.hudSwayVelX += Mth.clamp(pushX, -HUD_SWAY_IMPULSE_MAX, HUD_SWAY_IMPULSE_MAX);
		this.hudSwayVelY += Mth.clamp(pushY, -HUD_SWAY_IMPULSE_MAX, HUD_SWAY_IMPULSE_MAX);
		this.prevHudSwayX = this.hudSwayX;
		this.hudSwayVelX += -HUD_SWAY_STIFFNESS * this.hudSwayX - HUD_SWAY_DAMPING * this.hudSwayVelX;
		this.hudSwayX = Mth.clamp(this.hudSwayX + this.hudSwayVelX, -HUD_SWAY_LIMIT, HUD_SWAY_LIMIT);
		this.prevHudSwayY = this.hudSwayY;
		this.hudSwayVelY += -HUD_SWAY_STIFFNESS * this.hudSwayY - HUD_SWAY_DAMPING * this.hudSwayVelY;
		this.hudSwayY = Mth.clamp(this.hudSwayY + this.hudSwayVelY, -HUD_SWAY_LIMIT, HUD_SWAY_LIMIT);
	}

	private void tickDashFx() {
		int kept = 0;
		for (int i = 0; i < this.dashFxCount; i++) {
			int age = this.dashFxAge[i] + 1;
			if (age <= DASH_FX_TOTAL) {
				this.dashFxAge[kept++] = age;
			}
		}
		this.dashFxCount = kept;
	}

	private float dashFxSum() {
		float partial = partialTick();
		float sum = 0.0F;
		for (int i = 0; i < this.dashFxCount; i++) {
			sum += dashEnvelope(this.dashFxAge[i] + partial);
		}
		return sum;
	}

	private float dashFxOutProgress() {
		if (this.dashFxCount == 0) {
			return 0.0F;
		}
		float partial = partialTick();
		float youngest = Float.MAX_VALUE;
		for (int i = 0; i < this.dashFxCount; i++) {
			youngest = Math.min(youngest, this.dashFxAge[i] + partial);
		}
		if (youngest <= DASH_FX_IN_TICKS) {
			return 0.0F;
		}
		return smoothstep(Math.min((youngest - DASH_FX_IN_TICKS) / DASH_FX_OUT_TICKS, 1.0F));
	}

	private static float dashEnvelope(float elapsed) {
		if (elapsed < 0.0F) {
			return 0.0F;
		}
		if (elapsed <= DASH_FX_IN_TICKS) {
			return smoothstep(elapsed / DASH_FX_IN_TICKS);
		}
		float out = (elapsed - DASH_FX_IN_TICKS) / DASH_FX_OUT_TICKS;
		return out >= 1.0F ? 0.0F : 1.0F - smoothstep(out);
	}

	private static float smoothstep(float t) {
		t = Mth.clamp(t, 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}

	private static float deadzone(float value, float dead) {
		return Math.abs(value) <= dead ? 0.0F : value - Math.signum(value) * dead;
	}

	private static float softLimit(float value) {
		float abs = Math.abs(value);
		if (abs <= HUD_SWAY_KNEE) {
			return value;
		}
		float span = HUD_SWAY_MAX - HUD_SWAY_KNEE;
		float eased = HUD_SWAY_KNEE + span * (float) Math.tanh((abs - HUD_SWAY_KNEE) / span);
		return value < 0.0F ? -eased : eased;
	}
}
