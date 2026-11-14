package com.dev.client.mixin;

import com.dev.client.hook.FluidHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FluidState.class)
public class FluidStateMixin {
	@Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
	private void frayd$jesusLava(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, CallbackInfo info) {
		if (FluidHooks.fluidInside((FluidState) (Object) this, level, pos, entity, applier)) {
			info.cancel();
		}
	}
}
