package com.dev.client.gui.component;

import com.dev.client.gui.Palette;
import com.dev.client.setting.AimRegionSetting;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.ChoiceSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.EspListSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.RegistryListSetting;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.setting.NameListSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.Setting;
import com.dev.client.setting.TextSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public abstract class SettingElement extends GuiElement {
	public static final int HEIGHT = 15;
	protected static final int INSET = 8;

	private final Setting<?> setting;
	private float textScale = 1.0F;
	private String label;

	protected SettingElement(Setting<?> setting) {
		this.setting = setting;
	}

	public SettingElement withLabel(String label) {
		this.label = label;
		return this;
	}

	protected String label() {
		return this.label != null ? this.label : this.setting.displayName();
	}

	public SettingElement withTextScale(float textScale) {
		this.textScale = textScale;
		return this;
	}

	float textScale() {
		return this.textScale;
	}

	protected TextRenderer guiText() {
		return TextRenderer.gui().scaled(this.textScale);
	}

	public static SettingElement of(Setting<?> setting) {
		return switch (setting) {
			case BooleanSetting s -> new BooleanElement(s);
			case NumberSetting s -> new NumberElement(s);
			case EnumSetting<?> s -> enumElement(s);
			case ColorSetting s -> new ColorElement(s);
			case KeybindSetting s -> new KeybindElement(s);
			case HeaderSetting s -> new HeaderElement(s);
			case AimRegionSetting s -> new AimRegionElement(s);
			case EspListSetting<?> s -> espList(s);
			case RegistryListSetting<?> s -> new ListElement(s);
			case TextSetting s -> new TextElement(s);
			case NameListSetting s -> new NameListElement(s);
			case ChoiceSetting s -> new ChoiceElement(s);
			case ButtonSetting s -> new ActionElement(s);
			default -> throw new IllegalArgumentException("No GUI element for " + setting.getClass().getSimpleName());
		};
	}

	private static <T> EspListElement<T> espList(EspListSetting<T> setting) {
		return new EspListElement<>(setting);
	}

	private static <E extends Enum<E>> EnumElement<E> enumElement(EnumSetting<E> setting) {
		return new EnumElement<>(setting);
	}

	@Override
	public int height() {
		return HEIGHT;
	}

	@Override
	public boolean isVisible() {
		return this.setting.isVisible();
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		renderContent(graphics, text, palette, x, y, width, mouseX, mouseY);
	}

	protected abstract void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY);

	protected void drawLabel(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, boolean hovered) {
		int color = !this.setting.isActive() ? palette.overlay0() : hovered ? palette.text() : palette.subtext0();
		text.draw(graphics, label(), x + INSET, textY(text, y, HEIGHT), color, false);
	}

	protected static void drawRight(GuiGraphics graphics, TextRenderer text, String value, int x, int y, int width, int color) {
		text.draw(graphics, value, x + width - INSET + 2 - text.width(value), textY(text, y, HEIGHT), color, false);
	}
}
