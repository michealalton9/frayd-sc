package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class HeaderElement extends SettingElement {
	private final HeaderSetting setting;

	public HeaderElement(HeaderSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		String title = this.setting.displayName();
		int titleWidth = text.width(title);
		int textX = x + (width - titleWidth) / 2;
		text.draw(graphics, title, textX, textY(text, y, HEIGHT), palette.accent(), false);
		int lineY = y + HEIGHT / 2;
		int left = x + INSET;
		int right = x + width - INSET;
		if (left < textX - 4) {
			Draw.fill(graphics, left, lineY, textX - 4, lineY + 1, palette.button());
		}
		if (textX + titleWidth + 4 < right) {
			Draw.fill(graphics, textX + titleWidth + 4, lineY, right, lineY + 1, palette.button());
		}
	}
}
