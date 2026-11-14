package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.HeaderSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

import java.util.EnumMap;
import java.util.Map;

public class NoRender extends Module {
	private final Map<Target, BooleanSetting> toggles = new EnumMap<>(Target.class);

	public NoRender() {
		super("NoRender", Category.RENDER, "Hides distracting effects and overlays, like fog, fire and weather.");
		for (Section section : Section.values()) {
			register(new HeaderSetting(section.label));
			for (Target target : Target.values()) {
				if (target.section == section) {
					this.toggles.put(target, register(new BooleanSetting(target.label, false)));
				}
			}
		}
	}

	public static boolean hides(Target target) {
		NoRender noRender = ModuleManager.get(NoRender.class);
		return noRender.isEnabled() && noRender.toggles.get(target).get();
	}

	public static boolean hidesEffect(Holder<MobEffect> effect) {
		return (effect == MobEffects.BLINDNESS && hides(Target.BLINDNESS))
				|| (effect == MobEffects.DARKNESS && hides(Target.DARKNESS));
	}

	public static void registerHudHooks() {
		hideHudElement(VanillaHudElements.EXPERIENCE_LEVEL, Target.EXP_BAR);
		hideHudElement(VanillaHudElements.HEALTH_BAR, Target.HEALTH_BAR);
		hideHudElement(VanillaHudElements.FOOD_BAR, Target.FOOD_BAR);
		hideHudElement(VanillaHudElements.ARMOR_BAR, Target.ARMOR_BAR);
		hideHudElement(VanillaHudElements.BOSS_BAR, Target.BOSS_BAR);
	}

	private static void hideHudElement(Identifier element, Target target) {
		HudElementRegistry.replaceElement(element, original -> (graphics, deltaTracker) -> {
			if (!hides(target)) {
				original.render(graphics, deltaTracker);
			}
		});
	}

	private enum Section {
		OVERLAY("Overlay"),
		HUD("HUD"),
		WORLD("World");

		private final String label;

		Section(String label) {
			this.label = label;
		}
	}

	public enum Target {
		PORTAL_OVERLAY(Section.OVERLAY, "Portal Overlay"),
		SPYGLASS_OVERLAY(Section.OVERLAY, "Spyglass Overlay"),
		NAUSEA(Section.OVERLAY, "Nausea"),
		PUMPKIN_OVERLAY(Section.OVERLAY, "Pumpkin Overlay"),
		FIRE_OVERLAY(Section.OVERLAY, "Fire Overlay"),
		LIQUID_OVERLAY(Section.OVERLAY, "Liquid Overlay"),
		VIGNETTE(Section.OVERLAY, "Vignette"),
		TOTEM_ANIMATION(Section.OVERLAY, "Totem Animation"),
		TOASTS(Section.OVERLAY, "Disable Toasts"),

		EXP_BAR(Section.HUD, "Exp Bar"),
		HEALTH_BAR(Section.HUD, "Health Bar"),
		FOOD_BAR(Section.HUD, "Food Bar"),
		ARMOR_BAR(Section.HUD, "Armor Bar"),
		BOSS_BAR(Section.HUD, "Boss Bar"),

		WEATHER(Section.WORLD, "Weather"),
		BLINDNESS(Section.WORLD, "Blindness"),
		DARKNESS(Section.WORLD, "Darkness"),
		FOG(Section.WORLD, "Fog"),
		END_FLASHES(Section.WORLD, "End Flashes");

		private final Section section;
		private final String label;

		Target(Section section, String label) {
			this.section = section;
			this.label = label;
		}
	}
}
