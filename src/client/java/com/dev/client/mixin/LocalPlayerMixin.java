package com.dev.client.mixin;

import com.dev.client.hook.PlayerHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	@Inject(method = "aiStep", at = @At("HEAD"))
	private void frayd$sprintPause(CallbackInfo info) {
		PlayerHooks.beforeAiStep((LocalPlayer) (Object) this);
	}

	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Input;sprint()Z"))
	private boolean frayd$autoSprint(Input input, Operation<Boolean> original) {
		return PlayerHooks.sprintKey(input);
	}

	@Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
	private void frayd$blockPush(double x, double z, CallbackInfo info) {
		if (PlayerHooks.pushOutOfBlocks((LocalPlayer) (Object) this, x, z)) {
			info.cancel();
		}
	}
}
