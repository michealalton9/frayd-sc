package com.dev.client.module.render;

import com.dev.client.module.ModuleManager;
import net.minecraft.client.Minecraft;

public final class SmartCull {
	private static boolean off;
	private static boolean saved;

	private SmartCull() {
	}

	public static void sync(Minecraft mc) {
		if (mc == null || mc.options == null || mc.levelRenderer == null) {
			return;
		}
		boolean wanted = ModuleManager.get(Freecam.class).isActive() || ModuleManager.get(ViewClip.class).clipsCamera(mc);
		if (wanted == off) {
			return;
		}
		if (wanted) {
			saved = mc.smartCull;
			mc.smartCull = false;
		} else {
			mc.smartCull = saved;
		}
		off = wanted;
		mc.levelRenderer.needsUpdate();
	}
}
