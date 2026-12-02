package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import net.minecraft.client.player.LocalPlayer;

public class Sprint extends Module {
	private final BooleanSetting swim = register(new BooleanSetting("Swim", true));

	public Sprint() {
		super("Sprint", Category.MOVEMENT, "Always sprints, as if you were holding the sprint key.");
	}

	public boolean sprintKey(LocalPlayer player, boolean keyHeld) {
		if (!isEnabled()) {
			return keyHeld;
		}
		return keyHeld || this.swim.get() || !player.isInWater();
	}
}
