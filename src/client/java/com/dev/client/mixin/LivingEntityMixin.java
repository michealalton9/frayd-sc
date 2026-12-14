package com.dev.client.mixin;

import com.dev.client.hook.HandHooks;
import com.dev.client.hook.FluidHooks;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true)
	private void frayd$swingSpeed(CallbackInfoReturnable<Integer> cir) {
		cir.setReturnValue(HandHooks.swingDuration(cir.getReturnValueI(), (LivingEntity) (Object) this));
	}

	@Inject(method = "maxUpStep", at = @At("RETURN"), cancellable = true)
	private void frayd$jesusStep(CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(FluidHooks.maxUpStep(cir.getReturnValueF(), (LivingEntity) (Object) this));
	}
}
