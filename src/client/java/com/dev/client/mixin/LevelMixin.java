package com.dev.client.mixin;

import com.dev.client.hook.LevelHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelMixin {
	@Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
	private void frayd$timeChanger(CallbackInfoReturnable<Long> info) {
		Long time = LevelHooks.dayTime((Level) (Object) this);
		if (time != null) {
			info.setReturnValue(time);
		}
	}

	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
	private void frayd$blockEsp(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> info) {
		LevelHooks.afterSetBlock(info.getReturnValueZ(), (Level) (Object) this, pos);
	}

	@Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
	private void frayd$noRain(float partialTick, CallbackInfoReturnable<Float> info) {
		Float level = LevelHooks.weatherLevel((Level) (Object) this);
		if (level != null) {
			info.setReturnValue(level);
		}
	}

	@Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
	private void frayd$noThunder(float partialTick, CallbackInfoReturnable<Float> info) {
		Float level = LevelHooks.weatherLevel((Level) (Object) this);
		if (level != null) {
			info.setReturnValue(level);
		}
	}
}
