package com.dev.client.gui;

import net.minecraft.client.gui.GuiGraphics;

public final class GridOverlay {
	private static final int SPACING = 16;

	private GridOverlay() {
	}

	public static void render(GuiGraphics graphics, int width, int height, Palette palette) {
		int line = Theme.withAlpha(palette.overlay0(), 0x38);
		int centerX = width / 2;
		int centerY = height / 2;
		for (int x = centerX % SPACING; x < width; x += SPACING) {
			graphics.fill(x, 0, x + 1, height, line);
		}
		for (int y = centerY % SPACING; y < height; y += SPACING) {
			graphics.fill(0, y, width, y + 1, line);
		}
		int center = Theme.withAlpha(palette.accent(), 0x80);
		graphics.fill(centerX, 0, centerX + 1, height, center);
		graphics.fill(0, centerY, width, centerY + 1, center);
	}
}
