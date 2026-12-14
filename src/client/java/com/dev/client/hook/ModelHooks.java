package com.dev.client.hook;

import com.dev.client.module.render.HandOutline;
import com.dev.client.module.render.FullPlayerModels;
import com.dev.client.module.render.FunnyFlight;
import com.dev.client.module.render.KillEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public final class ModelHooks {
	private ModelHooks() {
	}

	public static void afterModelSetup(SubmitNodeStorage.ModelSubmit<?> submit) {
		KillEffects.poseModel(submit.model(), submit.state());
		FunnyFlight.pose(submit.model(), submit.state());
		FullPlayerModels.hide(submit.model(), submit.state());
	}

	public static void afterLayerSetup(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderState state) {
		KillEffects.poseModel(renderer.getModel(), state);
		FunnyFlight.pose(renderer.getModel(), state);
		FullPlayerModels.adjust(renderer.getModel(), state);
	}

	public static boolean renderHand(AvatarRenderer<?> renderer, PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin, ModelPart arm) {
		HandOutline.captureArm(renderer.getModel(), poseStack, skin, arm);
		return FullPlayerModels.renderHand(renderer.getModel(), poseStack, collector, light, arm);
	}
}
