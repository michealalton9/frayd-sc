package com.dev.client.module.other;

import com.dev.client.gui.WorldUi;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public class BlurBackground extends Module {
	private final NumberSetting strength = register(new NumberSetting("Strength", 5, 1, 20, 1, ""));
	private final BooleanSetting containers = register(new BooleanSetting("Containers", true));
	private final BooleanSetting otherScreens = register(new BooleanSetting("Other Screens", true));
	private final BooleanSetting fraydMenu = register(new BooleanSetting("Frayd Menu", true));
	private final BooleanSetting darken = register(new BooleanSetting("Darken", true));

	public BlurBackground() {
		super("BlurBackground", Category.CLIENT, "Blurs the world behind inventories, chests, signs, books and Frayd's menu, not just vanilla's own menus.");
	}

	public static int blurriness(int original) {
		BlurBackground module = ModuleManager.get(BlurBackground.class);
		return module.isEnabled() ? module.strength.get().intValue() : original;
	}

	public static boolean transparentBackground(Screen screen, GuiGraphics graphics) {
		BlurBackground module = ModuleManager.get(BlurBackground.class);
		if (!module.isEnabled()) {
			return false;
		}
		boolean wanted = screen instanceof AbstractContainerScreen<?> ? module.containers.get() : module.otherScreens.get();
		if (!wanted || Minecraft.getInstance().level == null) {
			return false;
		}
		blur(graphics);
		return !module.darken.get();
	}

	public static void fraydScreen(GuiGraphics graphics) {
		BlurBackground module = ModuleManager.get(BlurBackground.class);
		if (module.isEnabled() && module.fraydMenu.get() && !OverlayRenderer.isActive() && !WorldUi.isDrawing()
				&& Minecraft.getInstance().level != null) {
			blur(graphics);
		}
	}

	private static void blur(GuiGraphics graphics) {
		try {
			graphics.blurBeforeThisStratum();
		} catch (IllegalStateException ignored) {
		}
	}
}
