package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

final class ReleaseButton {
	private final boolean primary;
	private boolean pressed;
	private boolean hovered;
	private int x;
	private int y;
	private int width;
	private int height;

	ReleaseButton() {
		this(false);
	}

	ReleaseButton(boolean primary) {
		this.primary = primary;
	}

	void render(GuiGraphics graphics, TextRenderer text, Palette palette, String label, int labelColor,
			int x, int y, int width, int height, int mouseX, int mouseY) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		this.hovered = GuiElement.isOver(x, y, width, height, mouseX, mouseY);
		int background;
		int color;
		if (this.primary) {
			background = this.pressed && this.hovered ? Theme.mix(palette.accent(), palette.crust(), 0.3F)
					: this.hovered ? Theme.mix(palette.accent(), 0xFFFFFFFF, 0.15F) : palette.accent();
			color = palette.crust();
		} else {
			background = this.pressed && this.hovered ? palette.buttonPressed() : this.hovered ? palette.buttonHover() : palette.button();
			color = this.hovered && labelColor == palette.text() ? palette.accent() : labelColor;
		}
		Draw.roundedRect(graphics, x, y, width, height, height / 2.0F, background);
		int textX = x + (width - text.width(label)) / 2;
		int textY = y + (height - text.lineHeight()) / 2 + 1;
		text.draw(graphics, label, textX, textY, color, false);
	}

	boolean press(double mouseX, double mouseY, int button) {
		if (button == 0 && GuiElement.isOver(this.x, this.y, this.width, this.height, mouseX, mouseY)) {
			this.pressed = true;
			return true;
		}
		return false;
	}

	boolean release() {
		boolean fired = this.pressed && this.hovered;
		this.pressed = false;
		return fired;
	}
}
