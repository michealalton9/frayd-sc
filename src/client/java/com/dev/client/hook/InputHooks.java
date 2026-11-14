package com.dev.client.hook;

import com.dev.client.FraydClient;
import com.dev.client.inject.Injected;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.AutoBridger;
import com.dev.client.module.movement.AutoJump;
import com.dev.client.module.movement.SafeWalk;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.Zoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.lwjgl.glfw.GLFW;

public final class InputHooks {
	private static boolean menuRequested;

	private InputHooks() {
	}

	public static void keyPress(long window, int action, KeyEvent event) {
		if (action != GLFW.GLFW_PRESS) {
			return;
		}
		ModuleManager.onKeyPressed(event.key());
		ModuleManager.get(Overheat.class).onKeyPressed(event.key());
		Minecraft mc = Minecraft.getInstance();
		if (Injected.isActive() && FraydClient.isMenuKey(event) && mc.screen == null && window == mc.getWindow().handle()) {
			menuRequested = true;
		}
	}

	public static boolean scroll(long window, double xOffset, double yOffset) {
		return window == Minecraft.getInstance().getWindow().handle() && ModuleManager.get(Zoom.class).scroll(yOffset);
	}

	public static boolean takeMenuRequest() {
		boolean requested = menuRequested;
		menuRequested = false;
		return requested;
	}

	public static void afterInputTick(KeyboardInput input) {
		Input keys = ModuleManager.get(AutoBridger.class).input(input.keyPresses);
		if (keys != input.keyPresses) {
			input.keyPresses = keys;
			Access.setMoveVector(input, new Vec2(impulse(keys.left(), keys.right()), impulse(keys.forward(), keys.backward())).normalized());
		}
		input.keyPresses = ModuleManager.get(SafeWalk.class).input(input.keyPresses, Access.moveVector(input));
		input.keyPresses = ModuleManager.get(AutoJump.class).input(input.keyPresses);
		input.keyPresses = ModuleManager.get(Overheat.class).input(input.keyPresses);
		if (ModuleManager.get(Freecam.class).isActive() && !ModuleManager.get(AutoBridger.class).isDriving()) {
			input.keyPresses = Input.EMPTY;
			Access.setMoveVector(input, Vec2.ZERO);
		}
	}

	private static float impulse(boolean positive, boolean negative) {
		return positive == negative ? 0.0F : positive ? 1.0F : -1.0F;
	}
}
