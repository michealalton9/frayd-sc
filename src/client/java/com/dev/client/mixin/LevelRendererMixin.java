package com.dev.client.mixin;

import com.dev.client.hook.LevelHooks;
import com.dev.client.hook.XrayHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@WrapOperation(method = "doesMobEffectBlockSky", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/core/Holder;)Z"))
	private boolean frayd$skyThroughHiddenEffects(LivingEntity entity, Holder<MobEffect> effect, Operation<Boolean> original) {
		return LevelHooks.mobEffectBlocksSky(entity, effect);
	}

	@Inject(method = "getLightColor(Lnet/minecraft/client/renderer/LevelRenderer$BrightnessGetter;Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
			at = @At("RETURN"), cancellable = true)
	private static void frayd$xrayLight(LevelRenderer.BrightnessGetter getter, BlockAndTintGetter level, BlockState state, BlockPos pos,
			CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(XrayHooks.light(info.getReturnValueI(), getter, level, state));
	}

	@Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
	private void frayd$hideBlockOutline(CallbackInfo info) {
		if (LevelHooks.hideBlockOutline()) {
			info.cancel();
		}
	}

	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void frayd$captureView(GraphicsResourceAllocator allocator, DeltaTracker deltaTracker, boolean renderOutline, Camera camera,
			Matrix4f modelView, Matrix4f projection, Matrix4f cullingProjection, GpuBufferSlice fog, Vector4f fogColor, boolean renderSky,
			CallbackInfo info) {
		LevelHooks.beforeRenderLevel(allocator, deltaTracker, renderOutline, camera, modelView, projection);
	}

	@Inject(method = "submitEntities", at = @At("HEAD"))
	private void frayd$overheatArms(PoseStack poseStack, LevelRenderState levelState, SubmitNodeCollector collector, CallbackInfo info) {
		LevelHooks.beforeSubmitEntities(poseStack, levelState, collector);
	}
}
