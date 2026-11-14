package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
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
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
import java.util.function.Function;

public final class ItemHighlight {
	public static final RenderStateDataKey<Boolean> HIGHLIGHTED = RenderStateDataKey.create(() -> "frayd:item_highlight");

	private static final Identifier RESULT_TEXTURE = Frayd.id("item_highlight");
	private static final OutputTarget MASK_OUTPUT = new OutputTarget("frayd_item_mask", () -> ItemHighlight.mask);
	private static final OutputTarget RESULT_OUTPUT = new OutputTarget("frayd_item_highlight", () -> ItemHighlight.result);
	private static final RenderPipeline DILATE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
			.withLocation(Frayd.id("pipeline/item_highlight_dilate"))
			.withVertexShader("core/screenquad")
			.withFragmentShader(Frayd.id("post/item_highlight_dilate"))
			.withSampler("InSampler")
			.withUniform("HighlightConfig", UniformType.UNIFORM_BUFFER)
			.build();
	private static final RenderPipeline COMPOSITE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
			.withLocation(Frayd.id("pipeline/item_highlight"))
			.withVertexShader("core/screenquad")
			.withFragmentShader(Frayd.id("post/item_highlight"))
			.withSampler("InSampler")
			.withUniform("HighlightConfig", UniformType.UNIFORM_BUFFER)
			.build();
	private static final RenderPipeline ITEM = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(Frayd.id("pipeline/item_highlight_item"))
			.withVertexShader("core/position_tex_color")
			.withFragmentShader("core/position_tex_color")
			.withSampler("Sampler0")
			.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
			.withCull(false)
			.withoutBlend()
			.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
			.withDepthWrite(true)
			.build();
	private static final int CONFIG_SIZE = 32;

	private static final Map<Identifier, RenderType> MASK_TYPES = new HashMap<>();
	private static final Map<Identifier, RenderType> ITEM_TYPES = new HashMap<>();
	private static final Map<Identifier, ByteBufferBuilder> MASK_BYTES = new HashMap<>();
	private static final Map<Identifier, ByteBufferBuilder> ITEM_BYTES = new HashMap<>();
	private static final Map<Identifier, BufferBuilder> MASK_BUILDERS = new HashMap<>();
	private static final Map<Identifier, BufferBuilder> ITEM_BUILDERS = new HashMap<>();

	private static TextureTarget mask;
	private static TextureTarget dilated;
	private static TextureTarget result;
	private static TargetTexture resultTexture;
	private static GpuBuffer config;
	private static boolean capturing;
	private static boolean ready;

	private ItemHighlight() {
	}

	public static void register() {
		RenderPipelines.register(DILATE);
		RenderPipelines.register(COMPOSITE);
		RenderPipelines.register(ITEM);
	}

	public static void beginEntity(boolean highlighted) {
		capturing = highlighted;
	}

	public static void endEntity() {
		capturing = false;
	}

	public static boolean isCapturing() {
		return capturing;
	}

	public static void capture(PoseStack.Pose pose, List<BakedQuad> quads, int[] tints) {
		if (!capturing) {
			return;
		}
		for (BakedQuad quad : quads) {
			Identifier atlas = quad.sprite().atlasLocation();
			builder(MASK_BUILDERS, MASK_BYTES, atlas).putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, 1.0F, 0xF000F0, OverlayTexture.NO_OVERLAY);
			int tint = quad.isTinted() && tints != null && quad.tintIndex() < tints.length ? tints[quad.tintIndex()] : -1;
			builder(ITEM_BUILDERS, ITEM_BYTES, atlas).putBulkData(pose, quad, ARGB.redFloat(tint), ARGB.greenFloat(tint),
					ARGB.blueFloat(tint), 1.0F, 0xF000F0, OverlayTexture.NO_OVERLAY);
		}
	}

	public static void flush(Minecraft mc, int color, float thickness, boolean fill) {
		if (MASK_BUILDERS.isEmpty()) {
			return;
		}
		int width = mc.getMainRenderTarget().width;
		int height = mc.getMainRenderTarget().height;
		if (mask == null) {
			mask = new TextureTarget("Frayd item mask", width, height, false);
			dilated = new TextureTarget("Frayd item highlight dilated", width, height, false);
			result = new TextureTarget("Frayd item highlight", width, height, true);
			resultTexture = new TargetTexture();
			mc.getTextureManager().register(RESULT_TEXTURE, resultTexture);
			config = RenderSystem.getDevice().createBuffer(() -> "Frayd item highlight config",
					GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, CONFIG_SIZE);
		} else if (mask.width != width || mask.height != height) {
			mask.resize(width, height);
			dilated.resize(width, height);
			result.resize(width, height);
		}
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.clearColorTexture(mask.getColorTexture(), 0);
		draw(MASK_BUILDERS, MASK_TYPES, ItemHighlight::maskType);

		try (MemoryStack stack = MemoryStack.stackPush()) {
			float radius = Math.max(1.0F, thickness * mc.getWindow().getGuiScale() / 2.0F);
			encoder.writeToBuffer(config.slice(), Std140Builder.onStack(stack, CONFIG_SIZE)
					.putVec4(ARGB.redFloat(color), ARGB.greenFloat(color), ARGB.blueFloat(color), ARGB.alphaFloat(color))
					.putFloat(radius)
					.putFloat(fill ? 1.0F : 0.0F)
					.get());
		}
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd item highlight dilate", dilated.getColorTextureView(), OptionalInt.of(0))) {
			pass.setPipeline(DILATE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("HighlightConfig", config);
			pass.bindTexture("InSampler", mask.getColorTextureView(), sampler);
			pass.draw(0, 3);
		}
		encoder.clearColorAndDepthTextures(result.getColorTexture(), 0, result.getDepthTexture(), 1.0);
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd item highlight", result.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(COMPOSITE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("HighlightConfig", config);
			pass.bindTexture("InSampler", dilated.getColorTextureView(), sampler);
			pass.draw(0, 3);
		}
		if (fill) {
			discard(ITEM_BUILDERS);
		} else {
			draw(ITEM_BUILDERS, ITEM_TYPES, ItemHighlight::itemType);
		}
		resultTexture.show(result);
		ready = true;
	}

	public static void render(GuiGraphics graphics) {
		if (ready) {
			graphics.blit(RESULT_TEXTURE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0.0F, 1.0F, 1.0F, 0.0F);
		}
	}

	public static void dropStale() {
		discard(MASK_BUILDERS);
		discard(ITEM_BUILDERS);
		ready = false;
	}

	private static void draw(Map<Identifier, BufferBuilder> builders, Map<Identifier, RenderType> types, Function<Identifier, RenderType> type) {
		builders.forEach((atlas, builder) -> {
			MeshData mesh = builder.build();
			if (mesh != null) {
				types.computeIfAbsent(atlas, type).draw(mesh);
			}
		});
		builders.clear();
	}

	private static void discard(Map<Identifier, BufferBuilder> builders) {
		builders.values().forEach(builder -> {
			MeshData mesh = builder.build();
			if (mesh != null) {
				mesh.close();
			}
		});
		builders.clear();
	}

	private static BufferBuilder builder(Map<Identifier, BufferBuilder> builders, Map<Identifier, ByteBufferBuilder> bytes, Identifier atlas) {
		return builders.computeIfAbsent(atlas, id -> new BufferBuilder(
				bytes.computeIfAbsent(id, unused -> new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE)),
				VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR));
	}

	private static RenderType maskType(Identifier atlas) {
		return RenderType.create("frayd_item_mask", RenderSetup.builder(RenderPipelines.OUTLINE_NO_CULL)
				.withTexture("Sampler0", atlas)
				.setOutputTarget(MASK_OUTPUT)
				.createRenderSetup());
	}

	private static RenderType itemType(Identifier atlas) {
		return RenderType.create("frayd_item_highlight_item", RenderSetup.builder(ITEM)
				.withTexture("Sampler0", atlas)
				.setOutputTarget(RESULT_OUTPUT)
				.createRenderSetup());
	}

	private static final class TargetTexture extends AbstractTexture {
		void show(TextureTarget target) {
			this.texture = target.getColorTexture();
			this.textureView = target.getColorTextureView();
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		}

		@Override
		public void close() {
		}
	}
}
