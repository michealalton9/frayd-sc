package com.dev.client.gui.component;

import com.dev.client.gui.Palette;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class HintElement extends GuiElement {
	private static final int HEIGHT = 16;
	private static final float TEXT_SCALE = 0.85F;

	private final String label;

	public HintElement(String label) {
		this.label = label;
	}

	@Override
	public int height() {
		return HEIGHT;
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		TextRenderer small = text.scaled(TEXT_SCALE);
		String label = Lang.get(this.label);
		small.draw(graphics, label, x + (width - small.width(label)) / 2, textY(small, y, HEIGHT), palette.overlay0(), false);
	}
}
