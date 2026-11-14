package com.dev.client.gui.component;

import com.dev.client.gui.Palette;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public abstract class GuiElement {
	public abstract int height();

	public boolean isVisible() {
		return true;
	}

	public abstract void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY);

	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		return false;
	}

	public void mouseReleased() {
	}

	protected static boolean isOver(int x, int y, int width, int height, double mouseX, double mouseY) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	protected static int textY(TextRenderer text, int y, int rowHeight) {
		return y + (rowHeight - text.lineHeight()) / 2 + 1;
	}
}
