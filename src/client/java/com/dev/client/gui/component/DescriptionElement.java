package com.dev.client.gui.component;

import com.dev.client.gui.Palette;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

public class DescriptionElement extends GuiElement {
	private static final int INSET = 8;
	private static final int TOP = 4;
	private static final int BOTTOM = 2;
	private static final float TEXT_SCALE = 0.75F;

	private final String text;
	private final int width;

	public DescriptionElement(String text, int width) {
		this.text = text;
		this.width = width;
	}

	@Override
	public int height() {
		TextRenderer font = TextRenderer.gui().scaled(TEXT_SCALE);
		return TOP + wrap(font, this.text, this.width - INSET * 2).size() * (font.lineHeight() + 1) + BOTTOM;
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		TextRenderer font = text.scaled(TEXT_SCALE);
		int lineY = y + TOP;
		for (String line : wrap(font, this.text, width - INSET * 2)) {
			font.draw(graphics, line, x + INSET, lineY, palette.overlay0(), false);
			lineY += font.lineHeight() + 1;
		}
	}

	public static List<String> wrap(TextRenderer font, String text, int width) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			String candidate = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && font.width(candidate) > width) {
				lines.add(line.toString());
				line = new StringBuilder(word);
			} else {
				line = new StringBuilder(candidate);
			}
		}
		if (!line.isEmpty()) {
			lines.add(line.toString());
		}
		return lines;
	}
}
