package com.dev.client.mixin;

import com.dev.client.hook.GuiHooks;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Options.class)
public class OptionsMixin {
	@Inject(method = "getMenuBackgroundBlurriness", at = @At("RETURN"), cancellable = true)
	private void frayd$menuBlurriness(CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(GuiHooks.menuBlurriness(info.getReturnValueI()));
	}
}
