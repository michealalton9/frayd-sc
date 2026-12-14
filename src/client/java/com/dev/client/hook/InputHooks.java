package com.dev.client.hook;

import com.dev.client.FraydClient;
import com.dev.client.gui.WorldUi;
import com.dev.client.inject.Injected;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.AntiAfk;
import com.dev.client.module.movement.AutoBridger;
import com.dev.client.module.movement.AutoMove;
import com.dev.client.module.movement.Excavator;
import com.dev.client.module.movement.AutoJump;
import com.dev.client.module.movement.SafeWalk;
import com.dev.client.module.movement.WTap;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.StreamBypass;
import com.dev.client.module.render.Zoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

public final class InputHooks {
	private static boolean menuRequested;

	private InputHooks() {
	}

	public static boolean keyPress(long window, int action, KeyEvent event) {
		Minecraft mc = Minecraft.getInstance();
		if (action == GLFW.GLFW_PRESS && window == mc.getWindow().handle()) {
			ModuleManager.get(StreamBypass.class).panicKey(event.key());
		}
		if (WorldUi.keyPress(mc, window, action, event)) {
			return true;
		}
		if (action != GLFW.GLFW_PRESS) {
			return false;
		}
		ModuleManager.onKeyPressed(event.key());
		ModuleManager.get(Overheat.class).onKeyPressed(event.key());
		if (Injected.isActive() && FraydClient.isMenuKey(event) && mc.screen == null && window == mc.getWindow().handle()) {
			menuRequested = true;
		}
		return false;
	}

	public static boolean charTyped(long window, CharacterEvent event) {
		return WorldUi.charTyped(Minecraft.getInstance(), window, event);
	}

	public static boolean mouseButton(long window, MouseButtonInfo info, int action) {
		return WorldUi.mouseButton(Minecraft.getInstance(), window, info, action);
	}

	public static boolean scroll(long window, double xOffset, double yOffset) {
		Minecraft mc = Minecraft.getInstance();
		if (WorldUi.scroll(mc, window, xOffset, yOffset)) {
			return true;
		}
		return window == mc.getWindow().handle() && ModuleManager.get(Zoom.class).scroll(yOffset);
	}

	public static boolean takeMenuRequest() {
		boolean requested = menuRequested;
		menuRequested = false;
		return requested;
	}

	public static void afterInputTick(KeyboardInput input) {
		Input keys = ModuleManager.get(WTap.class).input(ModuleManager.get(AntiAfk.class).input(
				ModuleManager.get(Excavator.class).input(ModuleManager.get(AutoMove.class).input(ModuleManager.get(AutoBridger.class).input(input.keyPresses)))));
		if (keys != input.keyPresses) {
			input.keyPresses = keys;
			Access.setMoveVector(input, new Vec2(impulse(keys.left(), keys.right()), impulse(keys.forward(), keys.backward())).normalized());
		}
		input.keyPresses = ModuleManager.get(SafeWalk.class).input(input.keyPresses, Access.moveVector(input));
		input.keyPresses = ModuleManager.get(AutoJump.class).input(input.keyPresses);
		input.keyPresses = ModuleManager.get(Overheat.class).input(input.keyPresses);
		if (ModuleManager.get(Freecam.class).isActive() && !ModuleManager.get(AutoBridger.class).isDriving() && !ModuleManager.get(AutoMove.class).isDriving()) {
			input.keyPresses = Input.EMPTY;
			Access.setMoveVector(input, Vec2.ZERO);
		}
	}

	private static float impulse(boolean positive, boolean negative) {
		return positive == negative ? 0.0F : positive ? 1.0F : -1.0F;
	}
}
