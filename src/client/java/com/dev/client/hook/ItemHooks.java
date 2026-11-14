package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.ItemHighlight;
import com.dev.client.module.render.ItemLocator;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.item.ItemEntity;


public final class ItemHooks {
	private ItemHooks() {
	}

	public static void afterExtract(ItemEntity entity, ItemEntityRenderState state) {
		state.setData(ItemHighlight.HIGHLIGHTED, ModuleManager.get(ItemLocator.class).highlights(entity));
	}

	public static void beginSubmit(ItemEntityRenderState state) {
		ItemHighlight.beginEntity(Boolean.TRUE.equals(state.getData(ItemHighlight.HIGHLIGHTED)));
	}

	public static void endSubmit() {
		ItemHighlight.endEntity();
	}

	public static void afterLayerTransform(ItemStackRenderState.LayerRenderState layer, PoseStack poseStack) {
		if (ItemHighlight.isCapturing() && Access.drawsQuads(layer)) {
			ItemHighlight.capture(poseStack.last(), Access.quads(layer), Access.tints(layer));
		}
	}
}
