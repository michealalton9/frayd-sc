package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class ActionElement extends SettingElement {
	private static final int ROW_HEIGHT = 18;

	private final ButtonSetting setting;

	public ActionElement(ButtonSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	public int height() {
		return ROW_HEIGHT;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		int buttonWidth = width - INSET * 2;
		int buttonHeight = ROW_HEIGHT - 4;
		boolean hovered = isOver(x + INSET, y + 2, buttonWidth, buttonHeight, mouseX, mouseY);
		Draw.roundedRect(graphics, x + INSET, y + 2, buttonWidth, buttonHeight, buttonHeight / 2.0F, hovered ? palette.buttonHover() : palette.button());
		String label = this.setting.displayName();
		text.draw(graphics, label, x + (width - text.width(label)) / 2, textY(text, y + 2, buttonHeight), hovered ? palette.accent() : palette.text(), false);
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button == 0 && isOver(x + INSET, y + 2, width - INSET * 2, ROW_HEIGHT - 4, mouseX, mouseY)) {
			this.setting.press();
			return true;
		}
		return false;
	}
}
