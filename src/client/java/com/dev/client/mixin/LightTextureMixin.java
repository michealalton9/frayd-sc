package com.dev.client.mixin;

import com.dev.client.hook.LightHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightTexture.class)
public class LightTextureMixin {
	@WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
	private boolean frayd$fullbrightHasNightVision(LocalPlayer player, Holder<MobEffect> effect, Operation<Boolean> original) {
		return LightHooks.hasEffect(player, effect);
	}

	@WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
	private float frayd$fullbrightNightVisionScale(LivingEntity entity, float partialTick, Operation<Float> original) {
		return LightHooks.nightVisionScale(entity, partialTick);
	}

	@WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;getEffectBlendFactor(Lnet/minecraft/core/Holder;F)F"))
	private float frayd$noDarknessPulse(LocalPlayer player, Holder<MobEffect> effect, float partialTick, Operation<Float> original) {
		return LightHooks.effectBlendFactor(player, effect, partialTick);
	}

	@WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;"))
	private Object frayd$fullbrightGamma(OptionInstance<?> option, Operation<Object> original) {
		return LightHooks.optionValue(option);
	}
}
