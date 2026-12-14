package com.dev.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.dev.client.hook.HandHooks;
import com.dev.client.hook.GameRendererHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"))
	private float frayd$noScreenWarp(float portal, float nausea, Operation<Float> original) {
		return GameRendererHooks.screenWarp(portal, nausea);
	}

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;rotation()Lorg/joml/Quaternionf;"))
	private Quaternionf frayd$viewRotation(Camera camera, Operation<Quaternionf> original) {
		return GameRendererHooks.viewRotation(camera);
	}

	@Inject(method = "pick(F)V", at = @At("RETURN"))
	private void frayd$freecamPick(float partialTick, CallbackInfo info) {
		GameRendererHooks.afterPick(partialTick);
	}

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void frayd$zoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> info) {
		info.setReturnValue(GameRendererHooks.fov(info.getReturnValueF(), (GameRenderer) (Object) this, camera, partialTick, useFovSetting));
	}

	@WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"))
	private void frayd$handBob(GameRenderer renderer, PoseStack poseStack, float partialTick, Operation<Void> original) {
		HandHooks.bobView(renderer, poseStack, partialTick);
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"))
	private void frayd$overheatArms(float partialTick, boolean sleeping, Matrix4f view, CallbackInfo info) {
		GameRendererHooks.beforeItemInHand(partialTick, sleeping, view);
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void frayd$noFreecamHand(CallbackInfo info) {
		if (GameRendererHooks.hideHand()) {
			info.cancel();
		}
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void frayd$overlayStartFrame(CallbackInfo info) {
		GameRendererHooks.startFrame();
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/state/GuiRenderState;reset()V", shift = At.Shift.AFTER))
	private void frayd$overlayBeginGui(CallbackInfo info) {
		GameRendererHooks.beginGui();
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
	private void frayd$overlayEndFrame(GuiRenderer renderer, GpuBufferSlice fog, Operation<Void> original) {
		GameRendererHooks.renderGui(renderer, fog);
	}
}
