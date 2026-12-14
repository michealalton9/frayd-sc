package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.setting.NameListSetting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public class NameListElement extends SettingElement implements TextFocus.Target {
	private static final int ROW = 16;
	private static final int PILL_HEIGHT = 11;
	private static final int PILL_PADDING = 4;
	private static final int SPACING = 3;
	private static final String ADD = "+ Add";
	private static final String REMOVE = "Remove";
	private static final String PLACEHOLDER = "Username...";

	private final NameListSetting setting;
	private final EditableText editor = new EditableText(NameListSetting.MAX_LENGTH, NameListSetting.ALLOWED);

	public NameListElement(NameListSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	public int height() {
		return HEIGHT * 2 + this.setting.get().size() * ROW;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, false);
		drawRight(graphics, text, this.setting.get().size() + " listed", x, y, width, palette.overlay0());

		int boxY = y + HEIGHT + 2;
		int boxHeight = HEIGHT - 4;
		int addWidth = pillWidth(text, ADD);
		int addX = right(x, width) - addWidth;
		int boxX = x + INSET;
		int boxWidth = addX - SPACING - boxX;
		boolean typing = TextFocus.has(this);
		boolean boxHovered = isOver(boxX, boxY, boxWidth, boxHeight, mouseX, mouseY);
		Draw.roundedPanel(graphics, boxX, boxY, boxWidth, boxHeight, palette.crust(),
				typing ? palette.accent() : boxHovered ? palette.buttonHover() : palette.button());
		int textY = textY(text, boxY, boxHeight);
		String typed = this.editor.text();
		if (typed.isEmpty() && !typing) {
			text.draw(graphics, Lang.get(PLACEHOLDER), boxX + 4, textY, palette.overlay0(), false);
		} else {
			if (typing && this.editor.hasSelection()) {
				int from = boxX + 4 + text.width(typed.substring(0, this.editor.selectionStart()));
				int to = boxX + 4 + text.width(typed.substring(0, this.editor.selectionEnd()));
				graphics.fill(from, textY - 1, to, textY + text.lineHeight() - 1, Theme.withAlpha(palette.accent(), 0x70));
			}
			text.draw(graphics, typed, boxX + 4, textY, palette.text(), false);
			if (typing && !this.editor.hasSelection() && System.currentTimeMillis() / 500 % 2 == 0) {
				int caretX = boxX + 4 + text.width(typed.substring(0, this.editor.caret()));
				graphics.fill(caretX, textY - 1, caretX + 1, textY + text.lineHeight() - 1, palette.text());
			}
		}
		drawPill(graphics, text, palette, ADD, addX, y + HEIGHT + (HEIGHT - PILL_HEIGHT) / 2, addWidth, true, mouseX, mouseY);

		int rowY = y + HEIGHT * 2;
		int removeWidth = pillWidth(text, Lang.get(REMOVE));
		int removeX = right(x, width) - removeWidth;
		for (String name : this.setting.get()) {
			if (isOver(x, rowY, width, ROW, mouseX, mouseY)) {
				Draw.fill(graphics, x, rowY, x + width, rowY + ROW, Theme.withAlpha(palette.button(), 0x40));
			}
			text.draw(graphics, name, x + INSET, textY(text, rowY, ROW), palette.text(), false);
			drawPill(graphics, text, palette, Lang.get(REMOVE), removeX, rowY + (ROW - PILL_HEIGHT) / 2, removeWidth, false, mouseX, mouseY);
			rowY += ROW;
		}
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button != 0 || !isOver(x, y, width, height(), mouseX, mouseY)) {
			return false;
		}
		TextRenderer text = guiText();
		int addWidth = pillWidth(text, ADD);
		int addX = right(x, width) - addWidth;
		int inputY = y + HEIGHT;
		if (isOver(addX, inputY + (HEIGHT - PILL_HEIGHT) / 2, addWidth, PILL_HEIGHT, mouseX, mouseY)) {
			submit();
			return true;
		}
		if (isOver(x + INSET, inputY + 2, addX - SPACING - x - INSET, HEIGHT - 4, mouseX, mouseY)) {
			TextFocus.focus(this);
			return true;
		}
		int removeWidth = pillWidth(text, Lang.get(REMOVE));
		int removeX = right(x, width) - removeWidth;
		int rowY = y + HEIGHT * 2;
		for (String name : this.setting.get()) {
			if (isOver(removeX, rowY + (ROW - PILL_HEIGHT) / 2, removeWidth, PILL_HEIGHT, mouseX, mouseY)) {
				this.setting.remove(name);
				return true;
			}
			rowY += ROW;
		}
		return true;
	}

	@Override
	public void type(String text) {
		this.editor.insert(text);
	}

	@Override
	public void key(int key, int modifiers) {
		switch (key) {
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> submit();
			case GLFW.GLFW_KEY_ESCAPE -> TextFocus.clear();
			default -> this.editor.key(key, modifiers);
		}
	}

	@Override
	public void blur() {
	}

	private void submit() {
		if (this.setting.add(this.editor.text())) {
			this.editor.set("");
		}
	}

	private static int right(int x, int width) {
		return x + width - INSET + 2;
	}

	private static int pillWidth(TextRenderer text, String label) {
		return text.width(label) + PILL_PADDING * 2;
	}

	private static void drawPill(GuiGraphics graphics, TextRenderer text, Palette palette, String label, int x, int y, int width, boolean primary,
			int mouseX, int mouseY) {
		boolean over = isOver(x, y, width, PILL_HEIGHT, mouseX, mouseY);
		int fill = primary ? (over ? Theme.mix(palette.accent(), palette.text(), 0.2F) : palette.accent()) : over ? palette.buttonHover() : palette.button();
		Draw.roundedRect(graphics, x, y, width, PILL_HEIGHT, PILL_HEIGHT / 2.0F, fill);
		int color = primary ? palette.crust() : over ? palette.accent() : palette.text();
		text.draw(graphics, label, x + PILL_PADDING, y + (PILL_HEIGHT - text.lineHeight()) / 2 + 1, color, false);
	}
}
