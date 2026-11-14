package com.dev.client.mixin;

import com.dev.client.hook.OverlayHooks;
import net.minecraft.client.renderer.EndFlashState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EndFlashState.class)
public class EndFlashStateMixin {
	@Inject(method = "getIntensity", at = @At("RETURN"), cancellable = true)
	private void frayd$noIntensity(float partialTick, CallbackInfoReturnable<Float> info) {
		info.setReturnValue(OverlayHooks.endFlashIntensity(info.getReturnValueF()));
	}

	@Inject(method = "flashStartedThisTick", at = @At("RETURN"), cancellable = true)
	private void frayd$noFlash(CallbackInfoReturnable<Boolean> info) {
		info.setReturnValue(OverlayHooks.endFlashStarted(info.getReturnValueZ()));
	}
}
