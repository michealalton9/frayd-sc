package com.dev.client.hook;

import com.dev.client.hud.CoordinateBlur;
import com.dev.client.module.render.HandOutline;
import com.dev.client.module.render.HandView;
import com.dev.client.module.render.FullPlayerModels;
import com.dev.client.gui.WorldUi;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.overheat.ArmsPass;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.ItemHighlight;
import com.dev.client.module.render.NoRender;
import com.dev.client.module.render.WorldBuffers;
import com.dev.client.module.render.Zoom;
import com.dev.client.overlay.OverlayRenderer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class GameRendererHooks {
	private GameRendererHooks() {
	}

	public static void afterPick(float partialTick) {
		ModuleManager.get(Freecam.class).pick(Minecraft.getInstance(), partialTick);
	}

	public static float screenWarp(float portal, float nausea) {
		return Math.max(NoRender.hides(NoRender.Target.PORTAL_OVERLAY) ? 0.0F : portal,
				NoRender.hides(NoRender.Target.NAUSEA) ? 0.0F : nausea);
	}

	public static float fov(float original, GameRenderer renderer, Camera camera, float partialTick, boolean useFovSetting) {
		float fov = useFovSetting ? ModuleManager.get(Zoom.class).fov(original) : original;
		return fov + ModuleManager.get(Overheat.class).fovOffset();
	}

	public static Quaternionf viewRotation(Camera camera) {
		return ModuleManager.get(Overheat.class).viewRotation(camera);
	}

	public static boolean hideHand() {
		return ModuleManager.get(Freecam.class).isActive();
	}

	public static void startFrame() {
		OverlayRenderer.startFrame();
		WorldBuffers.dropStale();
		ItemHighlight.dropStale();
		HandOutline.startFrame();
		CoordinateBlur.startFrame();
		ModuleManager.get(HandView.class).startFrame(Minecraft.getInstance());
	}

	public static void beginGui() {
		OverlayRenderer.beginGui(Minecraft.getInstance());
		WorldUi.beginGui(Minecraft.getInstance());
	}

	public static void renderGui(GuiRenderer renderer, GpuBufferSlice fog) {
		renderer.render(fog);
		OverlayRenderer.endFrame(Minecraft.getInstance(), fog);
		WorldUi.endFrame(Minecraft.getInstance(), fog);
	}

	public static void beforeItemInHand(float partialTick, boolean sleeping, Matrix4f view) {
		FullPlayerModels.restore();
		ArmsPass.drawInHandPass(Minecraft.getInstance(), view);
	}
}
