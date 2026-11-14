package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.Fullbright;
import com.dev.client.module.render.NoRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public final class LightHooks {
	private LightHooks() {
	}

	public static boolean hasEffect(LocalPlayer player, Holder<MobEffect> effect) {
		if (effect == MobEffects.NIGHT_VISION && ModuleManager.get(Fullbright.class).isNightVisionActive()) {
			return true;
		}
		return player.hasEffect(effect);
	}

	public static float nightVisionScale(LivingEntity entity, float partialTick) {
		if (ModuleManager.get(Fullbright.class).isNightVisionActive()) {
			return 1.0F;
		}
		return GameRenderer.getNightVisionScale(entity, partialTick);
	}

	public static float effectBlendFactor(LocalPlayer player, Holder<MobEffect> effect, float partialTick) {
		if (effect == MobEffects.DARKNESS && NoRender.hides(NoRender.Target.DARKNESS)) {
			return 0.0F;
		}
		return player.getEffectBlendFactor(effect, partialTick);
	}

	public static Object optionValue(OptionInstance<?> option) {
		Fullbright fullbright = ModuleManager.get(Fullbright.class);
		if (fullbright.isGammaActive() && option == Minecraft.getInstance().options.gamma()) {
			return fullbright.gamma();
		}
		return option.get();
	}
}
