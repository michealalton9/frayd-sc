package com.dev.client.gui.component;

import com.dev.client.gui.Palette;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class BooleanElement extends SettingElement {
	private static final int BOX = 7;

	private final BooleanSetting setting;

	public BooleanElement(BooleanSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, isOver(x, y, width, HEIGHT, mouseX, mouseY));

		int boxX = x + width - INSET - BOX + 2;
		int boxY = y + (HEIGHT - BOX) / 2;
		graphics.renderOutline(boxX, boxY, BOX, BOX, palette.surface2());
		if (this.setting.get()) {
			graphics.fill(boxX + 1, boxY + 1, boxX + BOX - 1, boxY + BOX - 1, palette.accent());
		}
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button == 0 && isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			this.setting.toggle();
			return true;
		}
		return false;
	}
}
