package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.hook.Access;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

import java.util.function.Supplier;

final class MidasRender {
	static final Identifier GOLD = Frayd.id("textures/kill_effect/midas.png");
	static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
			.withLocation(Frayd.id("pipeline/midas"))
			.withVertexShader(Frayd.id("core/midas"))
			.withFragmentShader(Frayd.id("core/midas"))
			.withSampler("Sampler3")
			.withBlend(BlendFunction.TRANSLUCENT)
			.withCull(false)
			.build();

	private MidasRender() {
	}

	static RenderType renderType(Identifier texture, Supplier<Matrix4f> data) {
		return RenderType.create("frayd_midas", RenderSetup.builder(PIPELINE)
				.withTexture("Sampler0", texture)
				.withTexture("Sampler3", GOLD, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
				.useLightmap()
				.affectsCrumbling()
				.sortOnUpload()
				.setTextureTransform(new TextureTransform("frayd_midas", data))
				.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
				.createRenderSetup());
	}

	static boolean isArmorGlint(RenderType original) {
		return original.toString().contains("armor_entity_glint");
	}

	static boolean isArmor(RenderType original, Identifier texture) {
		RenderPipeline pipeline = original.pipeline();
		return pipeline == RenderPipelines.ARMOR_CUTOUT_NO_CULL || pipeline == RenderPipelines.ARMOR_DECAL_CUTOUT_NO_CULL
				|| pipeline == RenderPipelines.ARMOR_TRANSLUCENT || texture.getPath().startsWith("textures/entity/equipment/")
				|| texture.getPath().contains("armor_trims");
	}

	static Identifier sourceTexture(RenderType original) {
		if (original.format() != DefaultVertexFormat.NEW_ENTITY || original.pipeline().getLocation().getPath().contains("glint")) {
			return null;
		}
		return Access.renderTypeTexture(original, "Sampler0");
	}
}
