package com.dev.client.mixin;

import com.dev.client.hook.XrayHooks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
public class BlockMixin {
	@Inject(method = "shouldRenderFace", at = @At("HEAD"), cancellable = true)
	private static void frayd$xrayFaces(BlockState state, BlockState neighbor, Direction face, CallbackInfoReturnable<Boolean> info) {
		Boolean render = XrayHooks.renderFace(state, neighbor, face);
		if (render != null) {
			info.setReturnValue(render);
		}
	}
}
