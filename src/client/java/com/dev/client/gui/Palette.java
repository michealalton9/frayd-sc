package com.dev.client.gui;

import com.dev.client.hud.HudSettings;

public record Palette(int base, int mantle, int crust, int surface0, int surface1, int surface2, int overlay0,
		int subtext0, int text, int accent, int enabled, int disabled, int moduleBackground, int button) {
	public static Palette current() {
		Theme theme = HudSettings.THEME.get();
		UiStyle style = HudSettings.lookStyle();
		boolean custom = HudSettings.CUSTOM_THEME_COLOR.get();
		return new Palette(theme.base, theme.mantle, theme.crust, theme.surface0, theme.surface1, theme.surface2,
				theme.overlay0, theme.subtext0, theme.text,
				custom ? HudSettings.ACCENT_COLOR.get() : style.accent(theme),
				custom ? HudSettings.ENABLED_COLOR.get() : style.enabled(theme),
				custom ? HudSettings.DISABLED_COLOR.get() : style.disabled(theme),
				fadeBackground(custom ? HudSettings.MODULE_BACKGROUND.get() : style.background(theme)),
				custom ? HudSettings.BUTTON_COLOR.get() : style.button(theme));
	}

	public Palette withAccentText() {
		return new Palette(this.base, this.mantle, this.crust, this.surface0, this.surface1, this.surface2, this.overlay0,
				this.disabled, this.accent, this.accent, this.enabled, this.disabled,
				this.moduleBackground, this.button);
	}

	public static int fadeBackground(int color) {
		return Theme.withAlpha(color, backgroundAlpha(color >>> 24));
	}

	public static int backgroundAlpha(int alpha) {
		return Math.round(alpha * (float) Math.clamp(HudSettings.BACKGROUND_TRANSPARENCY.get(), 0.0, 1.0));
	}

	public int buttonHover() {
		return Theme.mix(this.button, this.text, 0.15F);
	}

	public int buttonPressed() {
		return Theme.mix(this.button, this.text, 0.3F);
	}
}
