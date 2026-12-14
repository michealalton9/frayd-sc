package com.dev.client.mixin;

import com.dev.client.hook.HandHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
	@WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
	private void frayd$handView(ItemInHandRenderer renderer, AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
			float attack, ItemStack stack, float equip, PoseStack poseStack, SubmitNodeCollector collector, int light, Operation<Void> original) {
		HandHooks.armWithItem(renderer, player, partialTick, pitch, hand, attack, stack, equip, poseStack, collector, light);
	}

	@Inject(method = "renderHandsWithItems", at = @At("RETURN"))
	private void frayd$handOutline(CallbackInfo info) {
		HandHooks.afterHands();
	}
}
