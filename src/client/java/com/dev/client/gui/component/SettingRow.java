package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.setting.Setting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class SettingRow extends GuiElement {
	private static final float RESET_SIZE = 11.5F;
	private static final int RESET_SPACE = 16;
	private static final float ICON_SIZE = 6.3F;

	private final Setting<?> setting;
	private final SettingElement element;

	public SettingRow(Setting<?> setting, float textScale) {
		this.setting = setting;
		this.element = SettingElement.of(setting).withTextScale(textScale);
	}

	@Override
	public boolean isVisible() {
		return this.element.isVisible();
	}

	@Override
	public int height() {
		return this.element.height();
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		TextRenderer rowText = text.scaled(this.element.textScale());
		this.element.render(graphics, rowText, palette, x, y, width - RESET_SPACE, mouseX, mouseY);
		float resetX = x + width - RESET_SPACE + 1;
		float resetY = y + (SettingElement.HEIGHT - RESET_SIZE) / 2.0F;
		boolean changed = !this.setting.isDefault();
		boolean over = changed && overReset(resetX, resetY, mouseX, mouseY);
		Draw.roundedRect(graphics, resetX, resetY, RESET_SIZE, RESET_SIZE, Draw.RADIUS, over ? palette.buttonHover() : palette.button());
		Draw.resetArrow(graphics, resetX + RESET_SIZE / 2.0F, resetY + RESET_SIZE / 2.0F, ICON_SIZE,
				changed ? (over ? palette.accent() : palette.text()) : palette.overlay0());
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		float resetX = x + width - RESET_SPACE + 1;
		float resetY = y + (SettingElement.HEIGHT - RESET_SIZE) / 2.0F;
		if (button == 0 && overReset(resetX, resetY, mouseX, mouseY)) {
			this.setting.reset();
			return true;
		}
		return this.element.mouseClicked(x, y, width - RESET_SPACE, mouseX, mouseY, button);
	}

	private static boolean overReset(float resetX, float resetY, double mouseX, double mouseY) {
		return mouseX >= resetX && mouseX < resetX + RESET_SIZE && mouseY >= resetY && mouseY < resetY + RESET_SIZE;
	}

	@Override
	public void mouseReleased() {
		this.element.mouseReleased();
	}
}
