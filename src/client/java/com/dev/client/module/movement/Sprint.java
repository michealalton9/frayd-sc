package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import net.minecraft.client.player.LocalPlayer;

import java.util.Random;

public class Sprint extends Module {
	private static final double STR_CHANCE = 0.2;

	private final BooleanSetting wTap = register(new BooleanSetting("W-Tap", true));
	private final BooleanSetting str = register(new BooleanSetting("STR", true));
	private final BooleanSetting swim = register(new BooleanSetting("Swim", true));

	private final Random random = new Random();
	private int pauseTicks;
	private boolean paused;

	public Sprint() {
		super("Sprint", Category.MOVEMENT, "Always sprints, as if you were holding the sprint key.");
		this.str.visibleWhen(this.wTap::get);
	}

	@Override
	protected void onDisable() {
		this.pauseTicks = 0;
		this.paused = false;
	}

	public void onAttack() {
		if (!isEnabled() || !this.wTap.get()) {
			return;
		}
		int ticks = 1;
		if (this.str.get() && this.random.nextDouble() < STR_CHANCE) {
			ticks += 1 + this.random.nextInt(2);
		}
		this.pauseTicks = ticks;
	}

	public void beforeMovement(LocalPlayer player) {
		this.paused = this.pauseTicks > 0;
		if (this.paused) {
			this.pauseTicks--;
			player.setSprinting(false);
		}
	}

	public boolean sprintKey(LocalPlayer player, boolean keyHeld) {
		if (this.paused) {
			return false;
		}
		if (!isEnabled()) {
			return keyHeld;
		}
		return keyHeld || this.swim.get() || !player.isInWater();
	}
}
