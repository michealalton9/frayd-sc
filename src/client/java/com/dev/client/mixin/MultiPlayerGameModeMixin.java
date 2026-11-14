package com.dev.client.mixin;

import com.dev.client.hook.PlayerHooks;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
	@Inject(method = "attack", at = @At("HEAD"))
	private void frayd$beforeAttack(Player player, Entity target, CallbackInfo info) {
		PlayerHooks.beforeAttack(player, target);
	}

	@Inject(method = "attack", at = @At("TAIL"))
	private void frayd$onAttack(Player player, Entity target, CallbackInfo info) {
		PlayerHooks.afterAttack();
	}
}
