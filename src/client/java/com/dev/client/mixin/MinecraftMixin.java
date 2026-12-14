package com.dev.client.mixin;

import com.dev.client.hook.PlayerHooks;
import com.dev.client.hook.XrayHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftMixin {
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;startAttack()Z"))
	private boolean frayd$attributeSwap(Minecraft mc, Operation<Boolean> original) {
		return PlayerHooks.startAttack(mc);
	}

	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;startUseItem()V"))
	private void frayd$accuratePlace(Minecraft mc, Operation<Void> original) {
		PlayerHooks.useItemKey(mc);
	}

	@Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;pick(F)V", shift = At.Shift.AFTER))
	private void frayd$autoBridge(CallbackInfo info) {
		PlayerHooks.afterPick((Minecraft) (Object) this);
	}

	@Inject(method = "useAmbientOcclusion", at = @At("HEAD"), cancellable = true)
	private static void frayd$xrayFlatLight(CallbackInfoReturnable<Boolean> info) {
		Boolean ambientOcclusion = XrayHooks.ambientOcclusion();
		if (ambientOcclusion != null) {
			info.setReturnValue(ambientOcclusion);
		}
	}

	@Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true)
	private void frayd$overlayTarget(CallbackInfoReturnable<RenderTarget> info) {
		RenderTarget overlay = PlayerHooks.mainRenderTarget();
		if (overlay != null) {
			info.setReturnValue(overlay);
		}
	}
}
