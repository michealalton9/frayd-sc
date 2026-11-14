package com.dev.client.mixin;

import com.dev.client.hook.GuiHooks;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Gui.class)
public class GuiMixin {
	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	private void frayd$noVignette(GuiGraphics graphics, Entity entity, CallbackInfo info) {
		if (GuiHooks.hideVignette()) {
			info.cancel();
		}
	}

	@Inject(method = "renderSpyglassOverlay", at = @At("HEAD"), cancellable = true)
	private void frayd$noSpyglassOverlay(GuiGraphics graphics, float scopeScale, CallbackInfo info) {
		if (GuiHooks.hideSpyglass()) {
			info.cancel();
		}
	}

	@Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
	private void frayd$noPortalOverlay(GuiGraphics graphics, float alpha, CallbackInfo info) {
		if (GuiHooks.hidePortal()) {
			info.cancel();
		}
	}

	@Inject(method = "renderConfusionOverlay", at = @At("HEAD"), cancellable = true)
	private void frayd$noNauseaOverlay(GuiGraphics graphics, float strength, CallbackInfo info) {
		if (GuiHooks.hideNausea()) {
			info.cancel();
		}
	}

	@Inject(method = "renderTextureOverlay", at = @At("HEAD"), cancellable = true)
	private void frayd$noPumpkinOverlay(GuiGraphics graphics, Identifier texture, float alpha, CallbackInfo info) {
		if (GuiHooks.hideTextureOverlay(graphics, texture)) {
			info.cancel();
		}
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	@Inject(method = "nextContextualInfoState", at = @At("RETURN"), cancellable = true)
	private void frayd$noExpBar(CallbackInfoReturnable info) {
		info.setReturnValue(GuiHooks.contextualInfo(info.getReturnValue()));
	}
}
