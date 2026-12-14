package com.dev.client.hud;

import com.dev.client.gui.Theme;
import com.dev.client.gui.UiStyle;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.Setting;
import com.dev.client.setting.TextSetting;
import com.dev.client.text.FontWeight;
import com.dev.client.text.FraydFont;
import com.dev.client.text.Language;

import java.util.List;

public final class HudSettings {
	private static final int OLD_FRAYD_ENABLED = 0xFFFFFFFF;
	public static final NumberSetting CLIENT_UI_SCALE = new NumberSetting("Client Ui Scale", 0.85, 0.5, 2.0, 0.05, "x");
	public static final NumberSetting BACKGROUND_TRANSPARENCY = new NumberSetting("Background Transparency", 0.5, 0.0, 1.0, 0.05, "");
	public static final BooleanSetting CUSTOM_FONT = new BooleanSetting("Custom Font", true);
	public static final EnumSetting<FraydFont> FONT = new EnumSetting<>("Font", FraydFont.INTER);
	public static final EnumSetting<FontWeight> FONT_THICKNESS = new EnumSetting<>("Font Thickness", FontWeight.REGULAR);
	public static final EnumSetting<NotificationMode> NOTIFICATIONS = new EnumSetting<>("Notifications", NotificationMode.IN_CHAT);
	public static final EnumSetting<Theme> THEME = new EnumSetting<>("Theme Accent", Theme.MOCHA) {
		@Override
		public void set(Theme theme) {
			Theme previous = get();
			super.set(theme);
			follow(lookStyle(), previous);
		}
	};
	public static final EnumSetting<UiStyle> LAST_UI_STYLE = new EnumSetting<>("Last UI Style", UiStyle.FRAYD);
	public static final EnumSetting<UiStyle> UI_STYLE = new EnumSetting<>("UI Style", UiStyle.FRAYD) {
		@Override
		public void set(UiStyle style) {
			UiStyle previous = lookStyle();
			super.set(style);
			if (style != UiStyle.JIMMY) {
				LAST_UI_STYLE.set(style);
			}
			follow(previous, THEME.get());
		}
	};
	public static final BooleanSetting CUSTOM_THEME_COLOR = new BooleanSetting("Custom Theme Color", false);
	public static final BooleanSetting BYPASS = new BooleanSetting("Bypass", true);
	public static final BooleanSetting SHOW_STUB = new BooleanSetting("Show Stub", false);
	public static final TextSetting WOLFRAM_KEY = new TextSetting("Wolfram Key", "", 64).notSaved();
	public static final ColorSetting ACCENT_COLOR = new ColorSetting("Accent Color", UiStyle.FRAYD.accent(Theme.MOCHA));
	public static final ColorSetting ENABLED_COLOR = new ColorSetting("Enabled Color", UiStyle.FRAYD.enabled(Theme.MOCHA));
	public static final ColorSetting DISABLED_COLOR = new ColorSetting("Disabled Color", UiStyle.FRAYD.disabled(Theme.MOCHA));
	public static final ColorSetting MODULE_BACKGROUND = new ColorSetting("Background Color", UiStyle.FRAYD.background(Theme.MOCHA));
	public static final ColorSetting BUTTON_COLOR = new ColorSetting("Button Color", UiStyle.FRAYD.button(Theme.MOCHA));

	public static final BooleanSetting MODULE_HUD = new BooleanSetting("Module HUD", true);
	public static final NumberSetting HUD_SCALE = new NumberSetting("Hud Scale Size", 0.70, 0.1, 2.0, 0.05, "x");
	public static final BooleanSetting CUSTOM_HUD_FONT = new BooleanSetting("Custom HUD Font", true);
	public static final EnumSetting<FraydFont> HUD_FONT = new EnumSetting<>("Font", FraydFont.INTER);
	public static final EnumSetting<FontWeight> HUD_FONT_THICKNESS = new EnumSetting<>("Font Thickness", FontWeight.REGULAR);
	public static final EnumSetting<StackSort> STACK_SORT = new EnumSetting<>("Stack Sort", StackSort.ALPHABETICAL);
	public static final ColorSetting HUD_COLOR = new ColorSetting("HUD Color", 0xFFFFFFFF);
	public static final BooleanSetting FPS_HUD = new BooleanSetting("FPS HUD", true);
	public static final BooleanSetting TPS_HUD = new BooleanSetting("TPS HUD", true);
	public static final BooleanSetting PING_HUD = new BooleanSetting("Ping HUD", true);
	public static final BooleanSetting SPEED_HUD = new BooleanSetting("Speed HUD", false);
	public static final BooleanSetting CURRENT_COORDS_HUD = new BooleanSetting("Current Cords HUD", false);
	public static final BooleanSetting NETHER_COORDS_HUD = new BooleanSetting("Nether Cords HUD", false);
	public static final BooleanSetting LOOK_DIRECTION_HUD = new BooleanSetting("Look Direction HUD", false);
	public static final BooleanSetting SPECTATOR_LIST_HUD = new BooleanSetting("Spectator List HUD", true);
	public static final BooleanSetting POTION_HUD = new BooleanSetting("Potion HUD", false);
	public static final BooleanSetting ARMOR_HUD = new BooleanSetting("Armor HUD", false);

	public static final EnumSetting<Language> LANGUAGE = new EnumSetting<>("Language", Language.AMERICAN_ENGLISH);
	public static final BooleanSetting HIDE_COORDINATES = new BooleanSetting("Hide Coordinates", false);

	public static final List<Setting<?>> CLIENT_UI = List.of(
			CLIENT_UI_SCALE, BACKGROUND_TRANSPARENCY, CUSTOM_FONT, FONT, FONT_THICKNESS, NOTIFICATIONS, THEME, UI_STYLE, CUSTOM_THEME_COLOR,
			ACCENT_COLOR, ENABLED_COLOR, DISABLED_COLOR, MODULE_BACKGROUND, BUTTON_COLOR, BYPASS, SHOW_STUB, LAST_UI_STYLE, LANGUAGE, HIDE_COORDINATES);

	public static final List<Setting<?>> ON_SCREEN_HUD = List.of(
			MODULE_HUD, HUD_SCALE, CUSTOM_HUD_FONT, HUD_FONT, HUD_FONT_THICKNESS, STACK_SORT, HUD_COLOR,
			FPS_HUD, TPS_HUD, PING_HUD, SPEED_HUD, CURRENT_COORDS_HUD, NETHER_COORDS_HUD, LOOK_DIRECTION_HUD, SPECTATOR_LIST_HUD, POTION_HUD, ARMOR_HUD);

	static {
		CLIENT_UI.forEach(setting -> setting.setOwner("Client"));
		ON_SCREEN_HUD.forEach(setting -> setting.setOwner("HUD"));
		FONT.activeWhen(CUSTOM_FONT::get);
		FONT_THICKNESS.activeWhen(CUSTOM_FONT::get);
		HUD_FONT.activeWhen(CUSTOM_HUD_FONT::get);
		HUD_FONT_THICKNESS.activeWhen(CUSTOM_HUD_FONT::get);
		ACCENT_COLOR.activeWhen(CUSTOM_THEME_COLOR::get);
		ENABLED_COLOR.activeWhen(CUSTOM_THEME_COLOR::get);
		DISABLED_COLOR.activeWhen(CUSTOM_THEME_COLOR::get);
		MODULE_BACKGROUND.activeWhen(CUSTOM_THEME_COLOR::get);
		BUTTON_COLOR.activeWhen(CUSTOM_THEME_COLOR::get);
		BYPASS.visibleWhen(() -> false);
		SHOW_STUB.visibleWhen(() -> false);
		LAST_UI_STYLE.visibleWhen(() -> false);
		UI_STYLE.onPick(style -> FONT_THICKNESS.set(FontWeight.MEDIUM));
	}

	private HudSettings() {
	}

	public static boolean isJimmy() {
		return UI_STYLE.get() == UiStyle.JIMMY;
	}

	public static UiStyle lookStyle() {
		UiStyle style = UI_STYLE.get();
		if (style != UiStyle.JIMMY) {
			return style;
		}
		return LAST_UI_STYLE.get() == UiStyle.JIMMY ? UiStyle.FRAYD : LAST_UI_STYLE.get();
	}

	public static void followLook() {
		follow(ENABLED_COLOR, OLD_FRAYD_ENABLED, lookStyle().enabled(THEME.get()));
		for (UiStyle style : UiStyle.values()) {
			if (style == UiStyle.JIMMY) {
				continue;
			}
			for (Theme theme : Theme.values()) {
				follow(style, theme);
			}
		}
	}

	private static void follow(UiStyle fromStyle, Theme fromTheme) {
		UiStyle style = lookStyle();
		Theme theme = THEME.get();
		follow(ACCENT_COLOR, fromStyle.accent(fromTheme), style.accent(theme));
		follow(ENABLED_COLOR, fromStyle.enabled(fromTheme), style.enabled(theme));
		follow(DISABLED_COLOR, fromStyle.disabled(fromTheme), style.disabled(theme));
		follow(MODULE_BACKGROUND, fromStyle.background(fromTheme), style.background(theme));
		follow(BUTTON_COLOR, fromStyle.button(fromTheme), style.button(theme));
	}

	private static void follow(ColorSetting color, int from, int to) {
		if (color.get() == from) {
			color.set(to);
		}
	}

	public static void resetColors() {
		UiStyle style = lookStyle();
		Theme theme = THEME.get();
		ACCENT_COLOR.set(style.accent(theme));
		ENABLED_COLOR.set(style.enabled(theme));
		DISABLED_COLOR.set(style.disabled(theme));
		MODULE_BACKGROUND.set(style.background(theme));
		BUTTON_COLOR.set(style.button(theme));
	}
}
