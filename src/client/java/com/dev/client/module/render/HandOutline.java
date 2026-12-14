package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

public final class HandOutline {
	private static final Identifier RESULT_TEXTURE = Frayd.id("hand_outline");
	private static final Identifier TRAIL_TEXTURE = Frayd.id("hand_trail");
	private static final OutputTarget MASK_OUTPUT = new OutputTarget("frayd_hand_mask", () -> HandOutline.mask);
	private static final RenderPipeline DILATE = post("hand_dilate", false);
	private static final RenderPipeline COMPOSE = post("hand_compose", false);
	private static final RenderPipeline TRAIL = post("hand_trail", true);
	private static final int CONFIG_SIZE = 80;
	private static final long TRAIL_STALE_NANOS = 150_000_000L;

	private static final Map<Identifier, RenderType> MASK_TYPES = new HashMap<>();
	private static final Map<Identifier, ByteBufferBuilder> MASK_BYTES = new HashMap<>();
	private static final Map<Identifier, BufferBuilder> MASK_BUILDERS = new HashMap<>();

	private static TextureTarget mask;
	private static TextureTarget dilated;
	private static TextureTarget result;
	private static final TextureTarget[] trails = new TextureTarget[2];
	private static int trailIndex;
	private static TargetTexture resultTexture;
	private static TargetTexture trailTexture;
	private static GpuBuffer config;
	private static boolean capturing;
	private static boolean ready;
	private static boolean trailReady;
	private static long lastFlush;
	private static long trailAliveUntil;
	private static float rainbowTime;

	private HandOutline() {
	}

	private static RenderPipeline post(String name, boolean previous) {
		RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
				.withLocation(Frayd.id("pipeline/" + name))
				.withVertexShader("core/screenquad")
				.withFragmentShader(Frayd.id("post/" + name))
				.withSampler("InSampler")
				.withUniform("HandConfig", UniformType.UNIFORM_BUFFER);
		if (previous) {
			builder.withSampler("PrevSampler");
		}
		return builder.build();
	}

	public static void register() {
		RenderPipelines.register(DILATE);
		RenderPipelines.register(COMPOSE);
		RenderPipelines.register(TRAIL);
	}

	public static void beginHand(boolean active) {
		capturing = active;
	}

	public static void endHand() {
		capturing = false;
	}

	public static boolean isCapturing() {
		return capturing;
	}

	public static void captureItem(PoseStack.Pose pose, List<BakedQuad> quads) {
		if (!capturing) {
			return;
		}
		for (BakedQuad quad : quads) {
			builder(quad.sprite().atlasLocation()).putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, 1.0F, 0xF000F0, OverlayTexture.NO_OVERLAY);
		}
	}

	public static void captureArm(PlayerModel model, PoseStack poseStack, Identifier skin, ModelPart arm) {
		if (!capturing) {
			return;
		}
		arm.resetPose();
		model.leftArm.zRot = -0.1F;
		model.rightArm.zRot = 0.1F;
		arm.render(poseStack, builder(skin), 0xF000F0, OverlayTexture.NO_OVERLAY);
	}

	public static void startFrame() {
		discard();
		ready = false;
	}

	public static void flush(Minecraft mc, Look look) {
		long now = System.nanoTime();
		float seconds = lastFlush == 0L ? 0.0F : Math.min(0.1F, (now - lastFlush) / 1.0E9F);
		lastFlush = now;
		rainbowTime += seconds * look.rainbowSpeed();
		boolean any = !MASK_BUILDERS.isEmpty();
		if (any && look.lasting()) {
			trailAliveUntil = now + (long) (look.lastingSeconds() * 1.0E9F) + TRAIL_STALE_NANOS;
		}
		boolean trail = look.lasting() && now < trailAliveUntil;
		if (!any && !trail) {
			discard();
			return;
		}
		prepare(mc);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.clearColorTexture(mask.getColorTexture(), 0);
		draw();
		float radius = Math.max(1.0F, look.width() * (float) mc.getWindow().getGuiScale() / 2.0F);
		float fade = look.lastingSeconds() > 0.0F ? seconds / look.lastingSeconds() : 1.0F;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(config.slice(), Std140Builder.onStack(stack, CONFIG_SIZE)
					.putVec4(ARGB.redFloat(look.outlineColor()), ARGB.greenFloat(look.outlineColor()), ARGB.blueFloat(look.outlineColor()),
							ARGB.alphaFloat(look.outlineColor()))
					.putVec4(ARGB.redFloat(look.fillColor()), ARGB.greenFloat(look.fillColor()), ARGB.blueFloat(look.fillColor()),
							ARGB.alphaFloat(look.fillColor()))
					.putVec4(ARGB.redFloat(look.lastingColor()), ARGB.greenFloat(look.lastingColor()), ARGB.blueFloat(look.lastingColor()),
							ARGB.alphaFloat(look.lastingColor()))
					.putVec4(radius, look.rainbow() ? 1.0F : 0.0F, rainbowTime, fade)
					.putVec4(look.outline() ? 1.0F : 0.0F, look.fill() ? 1.0F : 0.0F, 0.0F, 0.0F)
					.get());
		}
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd hand outline dilate", dilated.getColorTextureView(), OptionalInt.of(0))) {
			pass.setPipeline(DILATE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("HandConfig", config);
			pass.bindTexture("InSampler", mask.getColorTextureView(), sampler);
			pass.draw(0, 3);
		}
		ready = false;
		if (any && (look.outline() || look.fill())) {
			try (RenderPass pass = encoder.createRenderPass(() -> "Frayd hand outline", result.getColorTextureView(), OptionalInt.of(0))) {
				pass.setPipeline(COMPOSE);
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("HandConfig", config);
				pass.bindTexture("InSampler", dilated.getColorTextureView(), sampler);
				pass.draw(0, 3);
			}
			resultTexture.show(result, FilterMode.NEAREST);
			ready = true;
		}
		trailReady = false;
		if (trail) {
			TextureTarget previous = trails[trailIndex];
			TextureTarget next = trails[1 - trailIndex];
			try (RenderPass pass = encoder.createRenderPass(() -> "Frayd hand trail", next.getColorTextureView(), OptionalInt.of(0))) {
				pass.setPipeline(TRAIL);
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("HandConfig", config);
				pass.bindTexture("InSampler", dilated.getColorTextureView(), sampler);
				pass.bindTexture("PrevSampler", previous.getColorTextureView(), sampler);
				pass.draw(0, 3);
			}
			trailIndex = 1 - trailIndex;
			trailTexture.show(next, FilterMode.LINEAR);
			trailReady = true;
		}
	}

	private static void prepare(Minecraft mc) {
		int width = mc.getMainRenderTarget().width;
		int height = mc.getMainRenderTarget().height;
		if (mask == null) {
			mask = new TextureTarget("Frayd hand mask", width, height, false);
			dilated = new TextureTarget("Frayd hand outline dilated", width, height, false);
			result = new TextureTarget("Frayd hand outline", width, height, false);
			trails[0] = new TextureTarget("Frayd hand trail A", width, height, false);
			trails[1] = new TextureTarget("Frayd hand trail B", width, height, false);
			clearTrails();
			resultTexture = new TargetTexture();
			trailTexture = new TargetTexture();
			mc.getTextureManager().register(RESULT_TEXTURE, resultTexture);
			mc.getTextureManager().register(TRAIL_TEXTURE, trailTexture);
			config = RenderSystem.getDevice().createBuffer(() -> "Frayd hand outline config", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
					CONFIG_SIZE);
		} else if (mask.width != width || mask.height != height) {
			mask.resize(width, height);
			dilated.resize(width, height);
			result.resize(width, height);
			trails[0].resize(width, height);
			trails[1].resize(width, height);
			clearTrails();
		}
	}

	private static void clearTrails() {
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.clearColorTexture(trails[0].getColorTexture(), 0);
		encoder.clearColorTexture(trails[1].getColorTexture(), 0);
	}

	public static void render(GuiGraphics graphics) {
		if (trailReady && System.nanoTime() - lastFlush < TRAIL_STALE_NANOS) {
			graphics.blit(TRAIL_TEXTURE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0.0F, 1.0F, 1.0F, 0.0F);
		}
		if (ready) {
			graphics.blit(RESULT_TEXTURE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0.0F, 1.0F, 1.0F, 0.0F);
		}
	}

	private static void draw() {
		MASK_BUILDERS.forEach((texture, builder) -> {
			MeshData mesh = builder.build();
			if (mesh != null) {
				MASK_TYPES.computeIfAbsent(texture, HandOutline::maskType).draw(mesh);
			}
		});
		MASK_BUILDERS.clear();
	}

	private static void discard() {
		MASK_BUILDERS.values().forEach(builder -> {
			MeshData mesh = builder.build();
			if (mesh != null) {
				mesh.close();
			}
		});
		MASK_BUILDERS.clear();
	}

	private static BufferBuilder builder(Identifier texture) {
		return MASK_BUILDERS.computeIfAbsent(texture, id -> new BufferBuilder(
				MASK_BYTES.computeIfAbsent(id, unused -> new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE)),
				VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR));
	}

	private static RenderType maskType(Identifier texture) {
		return RenderType.create("frayd_hand_mask", RenderSetup.builder(RenderPipelines.OUTLINE_NO_CULL)
				.withTexture("Sampler0", texture)
				.setOutputTarget(MASK_OUTPUT)
				.createRenderSetup());
	}

	public record Look(boolean outline, int outlineColor, float width, boolean fill, int fillColor, boolean rainbow, float rainbowSpeed,
			boolean lasting, int lastingColor, float lastingSeconds) {
	}

	private static final class TargetTexture extends AbstractTexture {
		void show(TextureTarget target, FilterMode filter) {
			this.texture = target.getColorTexture();
			this.textureView = target.getColorTextureView();
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(filter);
		}

		@Override
		public void close() {
		}
	}
}
