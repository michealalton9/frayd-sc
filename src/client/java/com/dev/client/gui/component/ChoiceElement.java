package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.setting.ChoiceSetting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

public class ChoiceElement extends SettingElement {
	private static final int OPTION_HEIGHT = 12;
	private static final String NOTHING = "Nothing found";

	private final ChoiceSetting setting;
	private List<String> options = List.of();
	private boolean open;

	public ChoiceElement(ChoiceSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	public int height() {
		return HEIGHT + (this.open ? Math.max(1, this.options.size()) * OPTION_HEIGHT + 2 : 0);
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, isOver(x, y, width, HEIGHT, mouseX, mouseY));
		String value = this.setting.label() + (this.open ? " ▴" : " ▾");
		drawRight(graphics, text, value, x, y, width, palette.accent());

		if (!this.open) {
			return;
		}
		int listX = x + INSET;
		int listWidth = width - INSET * 2 + 2;
		int optionY = y + HEIGHT;
		Draw.fill(graphics, listX, optionY, listX + listWidth, optionY + Math.max(1, this.options.size()) * OPTION_HEIGHT + 1, palette.button());
		if (this.options.isEmpty()) {
			text.draw(graphics, Lang.get(NOTHING), listX + 4, textY(text, optionY, OPTION_HEIGHT), palette.overlay0(), false);
			return;
		}
		for (String option : this.options) {
			boolean selected = option.equals(this.setting.get());
			boolean hovered = isOver(listX, optionY, listWidth, OPTION_HEIGHT, mouseX, mouseY);
			if (hovered) {
				Draw.fill(graphics, listX, optionY, listX + listWidth, optionY + OPTION_HEIGHT, palette.buttonHover());
			}
			int color = selected ? palette.accent() : hovered ? palette.text() : palette.subtext0();
			text.draw(graphics, option, listX + 4, textY(text, optionY, OPTION_HEIGHT), color, false);
			optionY += OPTION_HEIGHT;
		}
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			this.open = !this.open;
			if (this.open) {
				this.options = this.setting.options();
			}
			return true;
		}
		if (!this.open) {
			return false;
		}
		int listX = x + INSET;
		int listWidth = width - INSET * 2 + 2;
		int optionY = y + HEIGHT;
		for (String option : this.options) {
			if (isOver(listX, optionY, listWidth, OPTION_HEIGHT, mouseX, mouseY)) {
				this.setting.set(option);
				this.open = false;
				return true;
			}
			optionY += OPTION_HEIGHT;
		}
		return isOver(x, y, width, height(), mouseX, mouseY);
	}
}
