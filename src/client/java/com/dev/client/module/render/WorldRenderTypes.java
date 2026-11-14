package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;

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

	public static final RenderType BEAM = RenderType.create("frayd_beam", RenderSetup.builder(RenderPipelines.BEACON_BEAM_OPAQUE)
			.withTexture("Sampler0", BeaconRenderer.BEAM_LOCATION)
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());
	public static final RenderType BEAM_GLOW = RenderType.create("frayd_beam_glow", RenderSetup.builder(RenderPipelines.BEACON_BEAM_TRANSLUCENT)
			.withTexture("Sampler0", BeaconRenderer.BEAM_LOCATION)
			.sortOnUpload()
			.setOutputTarget(OutputTarget.MAIN_TARGET)
			.createRenderSetup());

	private WorldRenderTypes() {
	}

	public static void register() {
		RenderPipelines.register(LINES_SEE_THROUGH_PIPELINE);
		RenderPipelines.register(QUADS_SEE_THROUGH_PIPELINE);
	}

	public static RenderType lines(boolean seeThrough) {
		return seeThrough ? LINES_SEE_THROUGH : LINES;
	}

	public static RenderType quads(boolean seeThrough) {
		return seeThrough ? QUADS_SEE_THROUGH : QUADS;
	}
}
