package com.dev.client.gui;

import com.dev.client.hud.HudEditorScreen;
import com.dev.client.module.render.SeedMapScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class FraydScreens {
	private FraydScreens() {
	}

	public static boolean isFrayd(Screen screen) {
		return screen instanceof ClickGuiScreen || screen instanceof ListPickerScreen<?> || screen instanceof HudEditorScreen
				|| screen instanceof SeedMapScreen;
	}

	public static boolean pausesAutomation(Minecraft mc) {
		return mc.screen != null && !isFrayd(mc.screen);
	}
}
