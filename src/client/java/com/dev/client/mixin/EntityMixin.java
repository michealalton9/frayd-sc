package com.dev.client.mixin;

import com.dev.client.hook.EntityHooks;
import com.dev.client.hook.PlayerHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "moveRelative", at = @At("HEAD"), cancellable = true)
	private void frayd$speed(float amount, Vec3 input, CallbackInfo info) {
		if (PlayerHooks.moveRelative((Entity) (Object) this, amount, input)) {
			info.cancel();
		}
	}

	@Inject(method = "isSuppressingBounce", at = @At("RETURN"), cancellable = true)
	private void frayd$antiBounce(CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(EntityHooks.suppressBounce(cir.getReturnValueZ(), (Entity) (Object) this));
	}
}
