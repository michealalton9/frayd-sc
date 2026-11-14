package com.dev.client.mixin;

import com.dev.client.hook.EntityHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;shouldEntityAppearGlowing(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean frayd$espGlow(Minecraft mc, Entity entity, Operation<Boolean> original) {
		return EntityHooks.appearGlowing(mc, entity);
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getTeamColor()I"))
	private int frayd$espGlowColor(Entity entity, Operation<Integer> original) {
		return EntityHooks.teamColor(entity);
	}

	@Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true)
	private void frayd$hidePlayerNametag(Entity entity, CallbackInfoReturnable<Component> cir) {
		if (EntityHooks.hideNameTag(entity)) {
			cir.setReturnValue(null);
		}
	}
}
