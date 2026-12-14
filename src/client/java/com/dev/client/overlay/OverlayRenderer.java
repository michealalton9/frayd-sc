package com.dev.client.overlay;

import com.dev.Frayd;
import com.dev.client.gui.WorldUi;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.StreamBypass;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.RenderPipelines;

public final class OverlayRenderer {
	private static final RenderPipeline BGRA = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
			.withLocation(Frayd.id("pipeline/overlay_bgra"))
			.withVertexShader("core/screenquad")
			.withFragmentShader(Frayd.id("post/overlay_bgra"))
			.withSampler("InSampler")
			.build();

	private static TextureTarget target;
	private static TextureTarget bgra;
	private static GuiRenderState guiState;
	private static GuiRenderer guiRenderer;
	private static GuiGraphics graphics;
	private static boolean redirecting;
	private static boolean cleared;
	private static GpuBuffer readback;
	private static boolean readbackPending;
	private static long nextPublishNanos;

	private OverlayRenderer() {
	}

	public static void register() {
		RenderPipelines.register(BGRA);
	}

	public static boolean isActive() {
		return ModuleManager.get(StreamBypass.class).isEnabled();
	}

	public static RenderTarget redirectTarget() {
		return redirecting ? target : null;
	}

	public static GuiGraphics gui(GuiGraphics vanilla) {
		return graphics != null && !WorldUi.isDrawing() ? graphics : vanilla;
	}

	public static void startFrame() {
		cleared = false;
	}

	public static void beginGui(Minecraft mc) {
		if (!isActive()) {
			graphics = null;
			return;
		}
		ModuleManager.get(StreamBypass.class).keepAlive();
		if (guiRenderer == null) {
			guiState = new GuiRenderState();
			guiRenderer = new GuiRenderer(guiState, mc.renderBuffers().bufferSource(),
					mc.gameRenderer.getSubmitNodeStorage(), mc.gameRenderer.getFeatureRenderDispatcher(), List.of());
		}
		guiState.reset();
		Window window = mc.getWindow();
		graphics = new GuiGraphics(mc, guiState, (int) mc.mouseHandler.getScaledXPos(window), (int) mc.mouseHandler.getScaledYPos(window));
	}

	public static void drawWorld(Minecraft mc, Runnable draw) {
		prepareTarget(mc);
		target.copyDepthFrom(mc.getMainRenderTarget());
		redirecting = true;
		try {
			draw.run();
		} finally {
			redirecting = false;
		}
	}

	public static void endFrame(Minecraft mc, GpuBufferSlice fog) {
		if (graphics == null) {
			return;
		}
		prepareTarget(mc);
		RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(target.getDepthTexture(), 1.0);
		redirecting = true;
		try {
			guiRenderer.render(fog);
		} finally {
			redirecting = false;
		}
		guiRenderer.incrementFrameNumber();
		graphics = null;
		publish();
	}

	private static void prepareTarget(Minecraft mc) {
		int width = mc.getWindow().getWidth();
		int height = mc.getWindow().getHeight();
		if (target == null) {
			target = new TextureTarget("Frayd overlay", width, height, true);
		} else if (target.width != width || target.height != height) {
			target.resize(width, height);
		}
		if (!cleared) {
			RenderSystem.getDevice().createCommandEncoder()
					.clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
			cleared = true;
		}
	}

	private static GpuTexture toBgra() {
		if (bgra == null) {
			bgra = new TextureTarget("Frayd overlay BGRA", target.width, target.height, false);
		} else if (bgra.width != target.width || bgra.height != target.height) {
			bgra.resize(target.width, target.height);
		}
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd overlay BGRA", bgra.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(BGRA);
			RenderSystem.bindDefaultUniforms(pass);
			pass.bindTexture("InSampler", target.getColorTextureView(), sampler);
			pass.draw(0, 3);
		}
		return bgra.getColorTexture();
	}

	private static void publish() {
		if (readbackPending || !OverlayLink.isRunning() || Minecraft.getInstance().getOverlay() != null) {
			return;
		}
		long now = System.nanoTime();
		if (now < nextPublishNanos) {
			return;
		}
		long interval = (long) (1.0E9 / ModuleManager.get(StreamBypass.class).updateRate());
		nextPublishNanos = Math.max(nextPublishNanos + interval, now);
		GpuDevice device = RenderSystem.getDevice();
		GpuTexture color = OverlayLink.wantsBgra() ? toBgra() : target.getColorTexture();
		int width = color.getWidth(0);
		int height = color.getHeight(0);
		long size = (long) width * height * color.getFormat().pixelSize();
		if (readback == null || readback.size() != size) {
			if (readback != null) {
				readback.close();
			}
			readback = device.createBuffer(() -> "Frayd overlay readback", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, size);
		}
		GpuBuffer buffer = readback;
		CommandEncoder encoder = device.createCommandEncoder();
		if (ModuleManager.get(StreamBypass.class).lowLatency()) {
			encoder.copyTextureToBuffer(color, buffer, 0, () -> {
			}, 0);
			try (GpuBuffer.MappedView view = encoder.mapBuffer(buffer, true, false)) {
				OverlayLink.writeFrame(view.data(), width, height);
			}
			return;
		}
		readbackPending = true;
		encoder.copyTextureToBuffer(color, buffer, 0, () -> {
			try (GpuBuffer.MappedView view = encoder.mapBuffer(buffer, true, false)) {
				OverlayLink.writeFrame(view.data(), width, height);
			} finally {
				readbackPending = false;
			}
		}, 0);
	}
}
