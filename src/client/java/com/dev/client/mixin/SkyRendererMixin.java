package com.dev.client.mixin;

import com.dev.client.hook.SkyHooks;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public class SkyRendererMixin {
	@Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
	private void frayd$skyDisc(int color, CallbackInfo info) {
		if (SkyHooks.skyDisc()) {
			info.cancel();
		}
	}

	@Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
	private void frayd$endSky(CallbackInfo info) {
		if (SkyHooks.skyDisc()) {
			info.cancel();
		}
	}

	@Inject(method = {"renderDarkDisc", "renderSunMoonAndStars", "renderSunriseAndSunset", "renderEndFlash"}, at = @At("HEAD"), cancellable = true)
	private void frayd$skyPart(CallbackInfo info) {
		if (SkyHooks.hideSkyPart()) {
			info.cancel();
		}
	}
}
