package com.dev.client.mixin;

import com.dev.client.hook.FogHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteBuffer;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
	@WrapOperation(method = "setupFog", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
	private void frayd$noFog(FogRenderer renderer, ByteBuffer buffer, int offset, Vector4f color,
			float environmentalStart, float environmentalEnd, float renderDistanceStart, float renderDistanceEnd,
			float skyEnd, float cloudEnd, Operation<Void> original) {
		FogHooks.updateBuffer(renderer, buffer, offset, color, environmentalStart, environmentalEnd, renderDistanceStart,
				renderDistanceEnd, skyEnd, cloudEnd);
	}
}
