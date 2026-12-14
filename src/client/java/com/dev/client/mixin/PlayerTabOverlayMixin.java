package com.dev.client.mixin;

import com.dev.client.hook.GuiHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
	@ModifyConstant(method = "getPlayerInfos", constant = @Constant(longValue = 80L))
	private long frayd$tabSize(long original) {
		return GuiHooks.tabSize(original);
	}

	@ModifyConstant(method = "render", constant = @Constant(intValue = 20))
	private int frayd$tabColumnHeight(int original) {
		return GuiHooks.tabColumnHeight(original);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"))
	private int frayd$tabWidth(int width, int max, Operation<Integer> original) {
		return GuiHooks.tabWidth(width, max);
	}

	@Inject(method = "getNameForDisplay", at = @At("HEAD"), cancellable = true)
	private void frayd$tabName(PlayerInfo info, CallbackInfoReturnable<Component> callback) {
		Component name = GuiHooks.tabName(info);
		if (name != null) {
			callback.setReturnValue(name);
		}
	}

	@Inject(method = "renderPingIcon", at = @At("HEAD"), cancellable = true)
	private void frayd$tabPing(GuiGraphics graphics, int width, int x, int y, PlayerInfo info, CallbackInfo callback) {
		if (GuiHooks.tabPing(graphics, width, x, y, info)) {
			callback.cancel();
		}
	}
}
