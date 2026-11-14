package com.dev.client.hook;

import com.dev.client.module.render.NoRender;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class OverlayHooks {
	private OverlayHooks() {
	}

	public static Boolean effectFog(MobEffectFogEnvironment environment) {
		return NoRender.hidesEffect(environment.getMobEffect()) ? Boolean.FALSE : null;
	}

	public static boolean hideFire() {
		return NoRender.hides(NoRender.Target.FIRE_OVERLAY);
	}

	public static boolean hideLiquid() {
		return NoRender.hides(NoRender.Target.LIQUID_OVERLAY);
	}

	public static boolean hideItemActivation(ItemStack stack) {
		return NoRender.hides(NoRender.Target.TOTEM_ANIMATION) && stack.is(Items.TOTEM_OF_UNDYING);
	}

	public static float endFlashIntensity(float original) {
		return NoRender.hides(NoRender.Target.END_FLASHES) ? 0.0F : original;
	}

	public static boolean endFlashStarted(boolean original) {
		return original && !NoRender.hides(NoRender.Target.END_FLASHES);
	}

	public static boolean hideToast() {
		return NoRender.hides(NoRender.Target.TOASTS);
	}
}
