package com.dev.client.mixin;

import com.dev.client.hook.FluidHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PowderSnowBlock.class)
public class PowderSnowBlockMixin {
	@Inject(method = "canEntityWalkOnPowderSnow", at = @At("HEAD"), cancellable = true)
	private static void frayd$jesus(Entity entity, CallbackInfoReturnable<Boolean> info) {
		Boolean walk = FluidHooks.walkOnPowderSnow(entity);
		if (walk != null) {
			info.setReturnValue(walk);
		}
	}
}
