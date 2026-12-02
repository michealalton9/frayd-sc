package com.dev.client.mixin;

import com.dev.client.hook.InputHooks;
import com.dev.client.hook.PlayerHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Inject(at = @At("HEAD"), method = "turnPlayer")
	private void frayd$applyAimAssist(double movementTime, CallbackInfo info) {
		PlayerHooks.beforeTurnPlayer((MouseHandler) (Object) this, movementTime);
	}

	@Inject(at = @At("HEAD"), method = "onButton", cancellable = true)
	private void frayd$worldUiClick(long window, MouseButtonInfo button, int action, CallbackInfo info) {
		if (InputHooks.mouseButton(window, button, action)) {
			info.cancel();
		}
	}

	@Inject(at = @At("HEAD"), method = "onScroll", cancellable = true)
	private void frayd$zoomScroll(long window, double xOffset, double yOffset, CallbackInfo info) {
		if (InputHooks.scroll(window, xOffset, yOffset)) {
			info.cancel();
		}
	}

	@Inject(at = @At("HEAD"), method = "handleAccumulatedMovement")
	private void frayd$applyBridgeAim(CallbackInfo info) {
		PlayerHooks.beforeMouseMovement();
	}

	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void frayd$freecamTurn(LocalPlayer player, double yRot, double xRot, Operation<Void> original) {
		PlayerHooks.turn(player, yRot, xRot);
	}
}
