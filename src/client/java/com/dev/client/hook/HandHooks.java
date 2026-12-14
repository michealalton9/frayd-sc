package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.HandOutline;
import com.dev.client.module.render.HandView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class HandHooks {
	private HandHooks() {
	}

	public static void armWithItem(ItemInHandRenderer renderer, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
			float attack, ItemStack stack, float equip, PoseStack poseStack, SubmitNodeCollector collector, int light) {
		HandView view = ModuleManager.get(HandView.class);
		if (view.hides(hand, stack)) {
			return;
		}
		poseStack.pushPose();
		float[] changed = view.apply(poseStack, player, hand, stack, attack, equip, partialTick);
		HandOutline.beginHand(view.outlines());
		try {
			Access.renderArmWithItem(renderer, player, partialTick, pitch, hand, changed[0], stack, changed[1], poseStack, collector, light);
		} finally {
			HandOutline.endHand();
			poseStack.popPose();
		}
	}

	public static void afterHands() {
		HandView view = ModuleManager.get(HandView.class);
		if (view.outlines()) {
			HandOutline.flush(Minecraft.getInstance(), view.look());
		}
	}

	public static void bobView(GameRenderer renderer, PoseStack poseStack, float partialTick) {
		if (!ModuleManager.get(HandView.class).noBob()) {
			Access.bobView(renderer, poseStack, partialTick);
		}
	}

	public static void beforeFire(PoseStack poseStack) {
		float drop = ModuleManager.get(HandView.class).fireDrop();
		if (drop > 0.0F && !OverlayHooks.hideFire()) {
			poseStack.translate(0.0F, -drop, 0.0F);
		}
	}

	public static void afterFire(PoseStack poseStack) {
		float drop = ModuleManager.get(HandView.class).fireDrop();
		if (drop > 0.0F && !OverlayHooks.hideFire()) {
			poseStack.translate(0.0F, drop, 0.0F);
		}
	}

	public static int swingDuration(int original, LivingEntity entity) {
		return entity == Minecraft.getInstance().player ? ModuleManager.get(HandView.class).swingDuration(original) : original;
	}
}
