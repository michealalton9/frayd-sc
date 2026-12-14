package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class ButtonElement extends GuiElement {
	private static final int HEIGHT = 18;
	private static final int INSET = 8;

	private final String label;
	private final Runnable action;

	public ButtonElement(String label, Runnable action) {
		this.label = label;
		this.action = action;
	}

	@Override
	public int height() {
		return HEIGHT;
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		boolean hovered = isOver(x + INSET, y + 2, width - INSET * 2, HEIGHT - 4, mouseX, mouseY);
		Draw.roundedRect(graphics, x + INSET, y + 2, width - INSET * 2, HEIGHT - 4, hovered ? palette.buttonHover() : palette.button());
		int textX = x + (width - text.width(Lang.get(this.label))) / 2;
		text.draw(graphics, Lang.get(this.label), textX, textY(text, y + 2, HEIGHT - 4), hovered ? palette.accent() : palette.text(), false);
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button == 0 && isOver(x + INSET, y + 2, width - INSET * 2, HEIGHT - 4, mouseX, mouseY)) {
			this.action.run();
			return true;
		}
		return false;
	}
}
