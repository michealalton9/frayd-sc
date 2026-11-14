package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.FreeLook;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.ViewClip;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class CameraHooks {
	private CameraHooks() {
	}

	public static void afterSetup(Camera camera, Level level, Entity entity, boolean detached, boolean mirrored, float partialTick) {
		Freecam freecam = ModuleManager.get(Freecam.class);
		if (freecam.isActive()) {
			Access.placeCamera(camera, freecam.yaw(), freecam.pitch(), freecam.position(partialTick));
		}
	}

	public static float viewYRot(Entity entity, float partialTick) {
		FreeLook freeLook = ModuleManager.get(FreeLook.class);
		return freeLook.isActive() && entity == Minecraft.getInstance().player ? freeLook.cameraYaw() : entity.getViewYRot(partialTick);
	}

	public static float viewXRot(Entity entity, float partialTick) {
		FreeLook freeLook = ModuleManager.get(FreeLook.class);
		return freeLook.isActive() && entity == Minecraft.getInstance().player ? freeLook.cameraPitch() : entity.getViewXRot(partialTick);
	}

	public static float eyeHeight(Entity entity) {
		return ModuleManager.get(Overheat.class).cameraEyeHeight(entity);
	}

	public static Float maxZoom(Camera camera, float distance) {
		return ModuleManager.get(ViewClip.class).isEnabled() ? distance : null;
	}
}
