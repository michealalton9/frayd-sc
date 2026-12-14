package com.dev.client.mixin;

import com.dev.client.hook.ModelHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {
	@Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
	private void frayd$renderHand(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin, ModelPart arm, boolean sleeve,
			CallbackInfo info) {
		if (ModelHooks.renderHand((AvatarRenderer<?>) (Object) this, poseStack, collector, light, skin, arm)) {
			info.cancel();
		}
	}
}
