package com.dev.client.mixin;

import com.dev.client.hook.PlayerHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	@Inject(method = "aiStep", at = @At("HEAD"))
	private void frayd$beforeAiStep(CallbackInfo info) {
		PlayerHooks.beforeAiStep((LocalPlayer) (Object) this);
	}

	@Inject(method = "aiStep", at = @At("RETURN"))
	private void frayd$afterAiStep(CallbackInfo info) {
		PlayerHooks.afterAiStep((LocalPlayer) (Object) this);
	}

	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Input;sprint()Z"))
	private boolean frayd$autoSprint(Input input, Operation<Boolean> original) {
		return PlayerHooks.sprintKey(input);
	}

	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
	private float frayd$elytraFlySpeed(Abilities abilities, Operation<Float> original) {
		return PlayerHooks.flyingSpeed(abilities);
	}

	@WrapOperation(method = "onSyncedDataUpdated", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundManager;play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;"))
	private SoundEngine.PlayResult frayd$elytraSound(SoundManager manager, SoundInstance sound, Operation<SoundEngine.PlayResult> original) {
		return PlayerHooks.elytraSound(manager, sound);
	}

	@WrapOperation(method = "rideTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;setInput(ZZZZ)V"))
	private void frayd$boatFlyInput(AbstractBoat boat, boolean left, boolean right, boolean forward, boolean backward, Operation<Void> original) {
		PlayerHooks.boatInput(boat, left, right, forward, backward);
	}

	@Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
	private void frayd$blockPush(double x, double z, CallbackInfo info) {
		if (PlayerHooks.pushOutOfBlocks((LocalPlayer) (Object) this, x, z)) {
			info.cancel();
		}
	}
}
