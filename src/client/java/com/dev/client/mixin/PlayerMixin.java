package com.dev.client.mixin;

import com.dev.client.hook.PlayerHooks;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "entityInteractionRange", at = @At("RETURN"), cancellable = true)
	private void frayd$entityReach(CallbackInfoReturnable<Double> cir) {
		cir.setReturnValue(PlayerHooks.entityRange(cir.getReturnValueD(), (Player) (Object) this));
	}

	@Inject(method = "blockInteractionRange", at = @At("RETURN"), cancellable = true)
	private void frayd$blockReach(CallbackInfoReturnable<Double> cir) {
		cir.setReturnValue(PlayerHooks.blockRange(cir.getReturnValueD(), (Player) (Object) this));
	}

	@Inject(method = "isStayingOnGroundSurface", at = @At("RETURN"), cancellable = true)
	private void frayd$safeWalk(CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(PlayerHooks.stayOnGround(cir.getReturnValueZ(), (Player) (Object) this));
	}
}
