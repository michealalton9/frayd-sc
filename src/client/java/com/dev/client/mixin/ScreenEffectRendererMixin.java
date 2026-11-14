package com.dev.client.mixin;

import com.dev.client.hook.OverlayHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class ScreenEffectRendererMixin {
	@Inject(method = "renderFire", at = @At("HEAD"), cancellable = true)
	private static void frayd$noFireOverlay(PoseStack poseStack, MultiBufferSource bufferSource, TextureAtlasSprite sprite, CallbackInfo info) {
		if (OverlayHooks.hideFire()) {
			info.cancel();
		}
	}

	@Inject(method = "renderWater", at = @At("HEAD"), cancellable = true)
	private static void frayd$noLiquidOverlay(Minecraft minecraft, PoseStack poseStack, MultiBufferSource bufferSource, CallbackInfo info) {
		if (OverlayHooks.hideLiquid()) {
			info.cancel();
		}
	}

	@Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
	private void frayd$noTotemAnimation(ItemStack stack, RandomSource random, CallbackInfo info) {
		if (OverlayHooks.hideItemActivation(stack)) {
			info.cancel();
		}
	}
}
