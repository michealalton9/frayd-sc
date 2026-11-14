package com.dev.client.module.movement;

import com.dev.client.gui.ClickGuiScreen;
import com.dev.client.gui.component.TextFocus;
import com.dev.client.hud.HudEditorScreen;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.UiMove;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class ScreenMovement {
	private static boolean moving;

	private ScreenMovement() {
	}

	public static void tick(Minecraft mc) {
		boolean allowed = mc.player != null && mc.screen != null && allows(mc.screen);
		if (!allowed && !moving) {
			return;
		}
		Window window = mc.getWindow();
		for (KeyMapping key : keys(mc.options)) {
			key.setDown((allowed || mc.screen == null) && isHeld(window, key));
		}
		moving = allowed;
	}

	private static boolean allows(Screen screen) {
		if (screen instanceof AbstractContainerScreen<?>) {
			return ModuleManager.get(GuiMove.class).isEnabled() && !typing(screen);
		}
		if (screen instanceof ClickGuiScreen || screen instanceof HudEditorScreen) {
			return ModuleManager.get(UiMove.class).isEnabled() && !TextFocus.isActive();
		}
		return false;
	}

	private static boolean typing(Screen screen) {
		return screen.children().stream().anyMatch(child -> child instanceof EditBox box && box.isFocused());
	}

	private static List<KeyMapping> keys(Options options) {
		return List.of(options.keyUp, options.keyDown, options.keyLeft, options.keyRight, options.keyJump, options.keySprint);
	}

	private static boolean isHeld(Window window, KeyMapping key) {
		InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(key);
		if (bound.getValue() == InputConstants.UNKNOWN.getValue()) {
			return false;
		}
		return switch (bound.getType()) {
			case KEYSYM -> InputConstants.isKeyDown(window, bound.getValue());
			case MOUSE -> GLFW.glfwGetMouseButton(window.handle(), bound.getValue()) == GLFW.GLFW_PRESS;
			default -> false;
		};
	}
}
