package com.dev.client.mixin.sodium;

import com.dev.client.hook.XrayHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AbstractBlockRenderContext.class, remap = false)
public class AbstractBlockRenderContextMixin {
	@WrapOperation(method = "shouldDrawSide", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/BlockAndTintGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
			remap = true))
	private BlockState frayd$xrayFaces(BlockAndTintGetter level, BlockPos pos, Operation<BlockState> original) {
		return XrayHooks.neighborState(level, pos);
	}
}
