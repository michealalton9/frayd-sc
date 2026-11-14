package com.dev.client.mixin;

import com.dev.client.hook.InputHooks;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
	@Inject(at = @At("HEAD"), method = "keyPress")
	private void frayd$moduleKeybinds(long window, int action, KeyEvent event, CallbackInfo info) {
		InputHooks.keyPress(window, action, event);
	}
}
