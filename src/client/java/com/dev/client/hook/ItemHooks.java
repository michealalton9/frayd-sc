package com.dev.client.hook;

import com.dev.client.module.render.HandOutline;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.ItemHighlight;
import com.dev.client.module.render.ItemLocator;
import com.dev.client.module.render.ToolTips;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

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
		if (HandOutline.isCapturing() && Access.drawsQuads(layer)) {
			HandOutline.captureItem(poseStack.last(), Access.quads(layer));
		}
	}

	public static Optional<TooltipComponent> tooltipImage(Optional<TooltipComponent> original, ItemStack stack) {
		return ModuleManager.get(ToolTips.class).image(original, stack);
	}
}
