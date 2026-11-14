package com.dev.client.mixin;

import com.dev.client.hook.OverlayHooks;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobEffectFogEnvironment.class)
public abstract class MobEffectFogEnvironmentMixin {
	@Inject(method = "isApplicable", at = @At("HEAD"), cancellable = true)
	private void frayd$noEffectFog(FogType fogType, Entity entity, CallbackInfoReturnable<Boolean> info) {
		Boolean applicable = OverlayHooks.effectFog((MobEffectFogEnvironment) (Object) this);
		if (applicable != null) {
			info.setReturnValue(applicable);
		}
	}
}
