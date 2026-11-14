package com.dev.client.mixin;

import com.dev.client.hook.CameraHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Inject(method = "setup", at = @At("RETURN"))
	private void frayd$freecam(Level level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo info) {
		CameraHooks.afterSetup((Camera) (Object) this, level, entity, detached, mirrored, partialTick);
	}

	@WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float frayd$freeLookYaw(Entity entity, float partialTick, Operation<Float> original) {
		return CameraHooks.viewYRot(entity, partialTick);
	}

	@WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float frayd$freeLookPitch(Entity entity, float partialTick, Operation<Float> original) {
		return CameraHooks.viewXRot(entity, partialTick);
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyeHeight()F"))
	private float frayd$eyeHeight(Entity entity, Operation<Float> original) {
		return CameraHooks.eyeHeight(entity);
	}

	@Inject(method = "getMaxZoom", at = @At("HEAD"), cancellable = true)
	private void frayd$viewClip(float distance, CallbackInfoReturnable<Float> info) {
		Float zoom = CameraHooks.maxZoom((Camera) (Object) this, distance);
		if (zoom != null) {
			info.setReturnValue(zoom);
		}
	}
}
