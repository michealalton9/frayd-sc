package com.dev.client.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class MouseSteps {
	private static final double TURN_SCALE = 0.15;

	private double leftoverYaw;
	private double leftoverPitch;

	public void turn(Minecraft mc, LocalPlayer player, double yawDegrees, double pitchDegrees) {
		double sensitivity = mc.options.sensitivity().get() * 0.6 + 0.2;
		double perStep = sensitivity * sensitivity * sensitivity * 8.0;
		double degreesPerStep = perStep * TURN_SCALE;
		this.leftoverYaw += yawDegrees / degreesPerStep;
		this.leftoverPitch += pitchDegrees / degreesPerStep;
		long yawSteps = Math.round(this.leftoverYaw);
		long pitchSteps = Math.round(this.leftoverPitch);
		this.leftoverYaw -= yawSteps;
		this.leftoverPitch -= pitchSteps;
		if (yawSteps != 0 || pitchSteps != 0) {
			player.turn(yawSteps * perStep, pitchSteps * perStep);
		}
	}

	public void reset() {
		this.leftoverYaw = 0.0;
		this.leftoverPitch = 0.0;
	}
}
