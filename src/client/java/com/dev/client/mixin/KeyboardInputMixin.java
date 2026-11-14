package com.dev.client.mixin;

import com.dev.client.hook.InputHooks;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void frayd$afterTick(CallbackInfo info) {
		InputHooks.afterInputTick((KeyboardInput) (Object) this);
	}
}
