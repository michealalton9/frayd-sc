package com.dev.client.mixin;

import com.dev.client.hook.EntityHooks;
import com.dev.client.hook.PlayerHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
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

	@WrapOperation(method = "updateFluidHeightAndDoFluidPushing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void frayd$fluidVelocity(Entity entity, Vec3 motion, Operation<Void> original) {
		EntityHooks.fluidPush(entity, motion);
	}

	@Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
	private void frayd$entityPush(double x, double y, double z, CallbackInfo info) {
		if (EntityHooks.push((Entity) (Object) this, x, y, z)) {
			info.cancel();
		}
	}

	@WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;maybeBackOffFromEdge(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/MoverType;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 frayd$overheatSpeed(Entity entity, Vec3 movement, MoverType type, Operation<Vec3> original) {
		return EntityHooks.backOffFromEdge(entity, movement, type);
	}
}
