package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.setting.TextSetting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public class TextElement extends SettingElement implements TextFocus.Target {
	private static final String ALLOWED = printable();
	private static final float BOX_SHARE = 0.55F;

	private final TextSetting setting;
	private final EditableText editor;
	private boolean selecting;
	private int boxX;
	private int boxY;
	private int boxWidth;
	private int boxHeight;
	private int textLeft;
	private int visibleStart;
	private TextRenderer boxText;

	public TextElement(TextSetting setting) {
		super(setting);
		this.setting = setting;
		this.editor = new EditableText(setting.maxLength(), ALLOWED);
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, isOver(x, y, width, HEIGHT, mouseX, mouseY));
		this.boxWidth = Math.round((width - INSET * 2) * BOX_SHARE);
		this.boxX = x + width - INSET + 2 - this.boxWidth;
		this.boxY = y + 2;
		this.boxHeight = HEIGHT - 4;
		this.boxText = text;
		boolean typing = TextFocus.has(this);
		boolean hovered = isOver(this.boxX, this.boxY, this.boxWidth, this.boxHeight, mouseX, mouseY);
		Draw.roundedPanel(graphics, this.boxX, this.boxY, this.boxWidth, this.boxHeight, palette.crust(),
				typing ? palette.accent() : hovered ? palette.buttonHover() : palette.button());
		int textY = textY(text, this.boxY, this.boxHeight);
		this.textLeft = this.boxX + 4;
		String full = typing ? this.editor.text() : this.setting.get();
		if (full.isEmpty() && !typing) {
			text.draw(graphics, Lang.get("Type here..."), this.textLeft, textY, palette.overlay0(), false);
			return;
		}
		if (typing && this.selecting) {
			this.editor.moveCaret(this.editor.indexAt(text, this.visibleStart, mouseX - this.textLeft), true);
		}
		int start = 0;
		while (start < full.length() && text.width(full.substring(start)) > this.boxWidth - 8 && (!typing || start < this.editor.caret())) {
			start++;
		}
		this.visibleStart = start;
		String shown = full.substring(start);
		if (typing && this.editor.hasSelection()) {
			int from = Math.clamp(this.editor.selectionStart() - start, 0, shown.length());
			int to = Math.clamp(this.editor.selectionEnd() - start, 0, shown.length());
			graphics.fill(this.textLeft + text.width(shown.substring(0, from)), textY - 1, this.textLeft + text.width(shown.substring(0, to)),
					textY + text.lineHeight() - 1, Theme.withAlpha(palette.accent(), 0x70));
		}
		text.draw(graphics, shown, this.textLeft, textY, palette.text(), false);
		if (typing && !this.editor.hasSelection() && System.currentTimeMillis() / 500 % 2 == 0) {
			int caretX = this.textLeft + text.width(shown.substring(0, Math.clamp(this.editor.caret() - start, 0, shown.length())));
			graphics.fill(caretX, textY - 1, caretX + 1, textY + text.lineHeight() - 1, palette.text());
		}
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button != 0 || !isOver(this.boxX, this.boxY, this.boxWidth, this.boxHeight, mouseX, mouseY)) {
			return isOver(x, y, width, HEIGHT, mouseX, mouseY);
		}
		boolean typing = TextFocus.has(this);
		TextFocus.focus(this);
		if (!typing) {
			this.editor.set(this.setting.get());
			this.editor.selectAll();
		} else if (this.boxText != null) {
			this.editor.moveCaret(this.editor.indexAt(this.boxText, this.visibleStart, mouseX - this.textLeft), false);
			this.selecting = true;
		}
		return true;
	}

	@Override
	public void mouseReleased() {
		this.selecting = false;
	}

	@Override
	public void type(String text) {
		if (this.editor.insert(text)) {
			this.setting.set(this.editor.text());
		}
	}

	@Override
	public void key(int key, int modifiers) {
		switch (key) {
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_ESCAPE -> TextFocus.clear();
			default -> {
				if (this.editor.key(key, modifiers)) {
					this.setting.set(this.editor.text());
				}
			}
		}
	}

	@Override
	public void blur() {
		this.selecting = false;
	}

	private static String printable() {
		StringBuilder chars = new StringBuilder();
		for (char c = 32; c < 127; c++) {
			chars.append(c);
		}
		return chars.toString();
	}
}
