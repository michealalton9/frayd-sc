package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.gui.WorldUi;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

public final class WorldRenderTypes {
	private static final RenderPipeline LINES_SEE_THROUGH_PIPELINE = RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
			.withLocation(Frayd.id("pipeline/lines_see_through"))
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withDepthWrite(false)
			.build();
	private static final RenderPipeline QUADS_SEE_THROUGH_PIPELINE = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withLocation(Frayd.id("pipeline/quads_see_through"))
			.withCull(false)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withDepthWrite(false)
			.build();

	private static final RenderPipeline WORLD_UI_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(Frayd.id("pipeline/world_ui"))
			.withVertexShader("core/position_tex_color")
			.withFragmentShader("core/position_tex_color")
			.withSampler("Sampler0")
			.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
			.withCull(false)
			.withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
			.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
			.withDepthWrite(false)
			.build();

	private static final RenderPipeline CHAMS_PIPELINE = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withLocation(Frayd.id("pipeline/chams"))
			.withCull(true)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withDepthWrite(false)
			.build();
	private static final RenderPipeline CHAMS_DEPTH_PIPELINE = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withLocation(Frayd.id("pipeline/chams_depth"))
			.withCull(true)
			.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
			.withDepthWrite(false)
			.build();
	private static final RenderPipeline RAY_GLOW_PIPELINE =rayPipeline("pipeline/ray_glow",
			new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ONE, DestFactor.ONE));
	private static final RenderPipeline RAY_HAZE_PIPELINE = rayPipeline("pipeline/ray_haze", BlendFunction.TRANSLUCENT);
	private static final Identifier RAY_FX = Frayd.id("textures/kill_effect/beam_fx.png");
	private static final Identifier RAY_CORE_TEXTURE = Frayd.id("textures/kill_effect/beam_core.png");

	public static final RenderType LINES = RenderType.create("frayd_lines", RenderSetup.builder(RenderPipelines.LINES_TRANSLUCENT)
			.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType LINES_SEE_THROUGH = RenderType.create("frayd_lines_see_through", RenderSetup.builder(LINES_SEE_THROUGH_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType BLOCK_LINES = RenderType.create("frayd_block_lines", RenderSetup.builder(LINES_SEE_THROUGH_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType BLOCK_QUADS = RenderType.create("frayd_block_quads", RenderSetup.builder(QUADS_SEE_THROUGH_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType ENTITY_LINES = RenderType.create("frayd_entity_lines", RenderSetup.builder(LINES_SEE_THROUGH_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType ENTITY_QUADS = RenderType.create("frayd_entity_quads", RenderSetup.builder(QUADS_SEE_THROUGH_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType QUADS = RenderType.create("frayd_quads", RenderSetup.builder(RenderPipelines.DEBUG_QUADS)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType QUADS_SEE_THROUGH = RenderType.create("frayd_quads_see_through", RenderSetup.builder(QUADS_SEE_THROUGH_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());

	public static final RenderType TEXTURED_BLOCKS = RenderType.create("frayd_textured_blocks", RenderSetup.builder(RenderPipelines.ENTITY_SOLID)
			.withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
			.useLightmap()
			.useOverlay()
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());

	public static final RenderType WORLD_UI = RenderType.create("frayd_world_ui", RenderSetup.builder(WORLD_UI_PIPELINE)
			.withTexture("Sampler0", WorldUi.TEXTURE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());

	public static final RenderType BEAM = RenderType.create("frayd_beam", RenderSetup.builder(RenderPipelines.BEACON_BEAM_OPAQUE)
			.withTexture("Sampler0", BeaconRenderer.BEAM_LOCATION)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType BEAM_GLOW = RenderType.create("frayd_beam_glow", RenderSetup.builder(RenderPipelines.BEACON_BEAM_TRANSLUCENT)
			.withTexture("Sampler0", BeaconRenderer.BEAM_LOCATION)
			.sortOnUpload()
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());

	public static final RenderType CHAMS = RenderType.create("frayd_chams", RenderSetup.builder(CHAMS_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType CHAMS_DEPTH = RenderType.create("frayd_chams_depth", RenderSetup.builder(CHAMS_DEPTH_PIPELINE)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType RAY_HAZE =RenderType.create("frayd_ray_haze", RenderSetup.builder(RAY_HAZE_PIPELINE)
			.withTexture("Sampler0", RAY_FX, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType RAY_CORE = RenderType.create("frayd_ray_core", RenderSetup.builder(RAY_GLOW_PIPELINE)
			.withTexture("Sampler0", RAY_CORE_TEXTURE, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR))
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType RAY_GLOW = RenderType.create("frayd_ray_glow", RenderSetup.builder(RAY_GLOW_PIPELINE)
			.withTexture("Sampler0", RAY_FX, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());

	private WorldRenderTypes() {
	}

	private static RenderPipeline rayPipeline(String location, BlendFunction blend) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
				.withLocation(Frayd.id(location))
				.withVertexShader("core/position_tex_color")
				.withFragmentShader("core/position_tex_color")
				.withSampler("Sampler0")
				.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
				.withCull(false)
				.withBlend(blend)
				.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
				.withDepthWrite(false)
				.build();
	}

	public static void register() {
		RenderPipelines.register(LINES_SEE_THROUGH_PIPELINE);
		RenderPipelines.register(QUADS_SEE_THROUGH_PIPELINE);
		RenderPipelines.register(WORLD_UI_PIPELINE);
		RenderPipelines.register(MidasRender.PIPELINE);
		RenderPipelines.register(RAY_GLOW_PIPELINE);
		RenderPipelines.register(CHAMS_PIPELINE);
		RenderPipelines.register(CHAMS_DEPTH_PIPELINE);
		RenderPipelines.register(RAY_HAZE_PIPELINE);
	}

	public static RenderType lines(boolean seeThrough) {
		return seeThrough ? LINES_SEE_THROUGH : LINES;
	}

	public static RenderType quads(boolean seeThrough) {
		return seeThrough ? QUADS_SEE_THROUGH : QUADS;
	}
}
