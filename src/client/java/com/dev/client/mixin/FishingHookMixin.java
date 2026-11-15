package com.dev.client.mixin;

import com.dev.client.hook.EntityHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
public class FishingHookMixin {
	@Inject(method = "pullEntity", at = @At("HEAD"), cancellable = true)
	private void frayd$fishingVelocity(Entity entity, CallbackInfo info) {
		if (EntityHooks.fishingPull((FishingHook) (Object) this, entity)) {
			info.cancel();
		}
	}
}
