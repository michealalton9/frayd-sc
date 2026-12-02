package com.dev.client.hook;

import com.dev.client.module.render.KillEffects;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public final class ModelHooks {
	private ModelHooks() {
	}

	public static void afterModelSetup(SubmitNodeStorage.ModelSubmit<?> submit) {
		KillEffects.poseModel(submit.model(), submit.state());
	}

	public static void afterLayerSetup(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderState state) {
		KillEffects.poseModel(renderer.getModel(), state);
	}
}
