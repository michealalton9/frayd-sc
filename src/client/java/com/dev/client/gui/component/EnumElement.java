package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.setting.EnumSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class EnumElement<E extends Enum<E>> extends SettingElement {
	private static final int OPTION_HEIGHT = 12;

	private final EnumSetting<E> setting;
	private final E[] options;
	private boolean open;

	public EnumElement(EnumSetting<E> setting) {
		super(setting);
		this.setting = setting;
		this.options = setting.values();
	}

	@Override
	public int height() {
		return HEIGHT + (this.open ? this.options.length * OPTION_HEIGHT + 2 : 0);
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, isOver(x, y, width, HEIGHT, mouseX, mouseY));
		String value = this.setting.displayOption(this.setting.get().toString()) + (this.open ? " ▴" : " ▾");
		drawRight(graphics, text, value, x, y, width, palette.accent());

		if (!this.open) {
			return;
		}
		int listX = x + INSET;
		int listWidth = width - INSET * 2 + 2;
		int optionY = y + HEIGHT;
		Draw.fill(graphics, listX, optionY, listX + listWidth, optionY + this.options.length * OPTION_HEIGHT + 1, palette.button());
		for (E option : this.options) {
			boolean selected = option == this.setting.get();
			boolean hovered = isOver(listX, optionY, listWidth, OPTION_HEIGHT, mouseX, mouseY);
			if (hovered) {
				Draw.fill(graphics, listX, optionY, listX + listWidth, optionY + OPTION_HEIGHT, palette.buttonHover());
			}
			int color = selected ? palette.accent() : hovered ? palette.text() : palette.subtext0();
			text.draw(graphics, this.setting.displayOption(option.toString()), listX + 4, textY(text, optionY, OPTION_HEIGHT), color, false);
			optionY += OPTION_HEIGHT;
		}
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			this.open = !this.open;
			return true;
		}
		if (!this.open) {
			return false;
		}
		int listX = x + INSET;
		int listWidth = width - INSET * 2 + 2;
		int optionY = y + HEIGHT;
		for (E option : this.options) {
			if (isOver(listX, optionY, listWidth, OPTION_HEIGHT, mouseX, mouseY)) {
				this.setting.pick(option);
				this.open = false;
				return true;
			}
			optionY += OPTION_HEIGHT;
		}
		return isOver(x, y, width, height(), mouseX, mouseY);
	}
}
