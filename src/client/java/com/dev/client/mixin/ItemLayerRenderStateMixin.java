package com.dev.client.mixin;

import com.dev.client.hook.ItemHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public class ItemLayerRenderStateMixin {
	@Inject(method = "submit", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lnet/minecraft/client/renderer/block/model/ItemTransform;apply(ZLcom/mojang/blaze3d/vertex/PoseStack$Pose;)V"))
	private void frayd$captureForHighlight(PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay, int outline,
			CallbackInfo info) {
		ItemHooks.afterLayerTransform((ItemStackRenderState.LayerRenderState) (Object) this, poseStack);
	}
}
