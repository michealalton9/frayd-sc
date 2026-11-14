package com.dev.client.mixin;

import com.dev.client.hook.OverlayHooks;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastManager.class)
public class ToastManagerMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void frayd$noToasts(Toast toast, CallbackInfo info) {
		if (OverlayHooks.hideToast()) {
			info.cancel();
		}
	}
}
