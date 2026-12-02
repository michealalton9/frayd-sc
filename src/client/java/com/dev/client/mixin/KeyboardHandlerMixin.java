package com.dev.client.mixin;

import com.dev.client.hook.InputHooks;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
	@Inject(at = @At("HEAD"), method = "keyPress", cancellable = true)
	private void frayd$moduleKeybinds(long window, int action, KeyEvent event, CallbackInfo info) {
		if (InputHooks.keyPress(window, action, event)) {
			info.cancel();
		}
	}

	@Inject(at = @At("HEAD"), method = "charTyped", cancellable = true)
	private void frayd$worldUiChars(long window, CharacterEvent event, CallbackInfo info) {
		if (InputHooks.charTyped(window, event)) {
			info.cancel();
		}
	}
}
