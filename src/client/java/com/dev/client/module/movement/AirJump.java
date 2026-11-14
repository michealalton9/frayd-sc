package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public class AirJump extends Module {
	private boolean jumpWasDown;

	public AirJump() {
		super("AirJump", Category.MOVEMENT, "Lets you jump again while you're in the air.");
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		boolean jumpDown = mc.options.keyJump.isDown();
		boolean pressed = jumpDown && !this.jumpWasDown;
		this.jumpWasDown = jumpDown;
		if (!isEnabled() || player == null || !pressed || mc.screen != null) {
			return;
		}
		if (player.onGround() || player.getAbilities().flying || player.isFallFlying() || player.isPassenger() || player.onClimbable()) {
			return;
		}
		player.jumpFromGround();
	}
}
