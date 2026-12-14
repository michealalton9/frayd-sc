package com.dev.client.mixin;

import com.dev.client.hook.ItemHooks;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(ItemStack.class)
public class ItemStackMixin {
	@Inject(method = "getTooltipImage", at = @At("RETURN"), cancellable = true)
	private void frayd$tooltipImage(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
		cir.setReturnValue(ItemHooks.tooltipImage(cir.getReturnValue(), (ItemStack) (Object) this));
	}
}
