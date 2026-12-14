package com.dev.client.gui.component;

import com.dev.client.config.Presets;
import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public class PresetNameElement extends GuiElement implements TextFocus.Target {
	private static final int HEIGHT = 28;
	private static final int INSET = 6;
	private static final int FIELD_HEIGHT = 15;
	private static final int BUTTON_WIDTH = 44;
	private static final int GAP = 4;
	private static final float BUTTON_TEXT_SCALE = 0.85F;

	private final ReleaseButton save = new ReleaseButton(true);
	private String name = "";
	private int fieldX;
	private int fieldY;
	private int fieldWidth;

	@Override
	public int height() {
		return HEIGHT;
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		int top = y + 5;
		this.fieldX = x + INSET;
		this.fieldY = top;
		this.fieldWidth = width - INSET * 2 - BUTTON_WIDTH - GAP;
		boolean active = TextFocus.has(this);
		boolean hovered = isOver(this.fieldX, top, this.fieldWidth, FIELD_HEIGHT, mouseX, mouseY);
		Draw.roundedPanel(graphics, this.fieldX, top, this.fieldWidth, FIELD_HEIGHT, palette.crust(),
				active ? palette.accent() : hovered ? palette.buttonHover() : palette.button());
		TextRenderer fieldText = text.scaled(BUTTON_TEXT_SCALE);
		int textY = top + (FIELD_HEIGHT - fieldText.lineHeight()) / 2 + 1;
		int room = this.fieldWidth - 12;
		if (this.name.isEmpty() && !active) {
			fieldText.draw(graphics, Lang.get("Name a new preset..."), this.fieldX + 6, textY, palette.overlay0(), false);
		} else {
			String shown = this.name;
			while (!shown.isEmpty() && fieldText.width(shown) > room) {
				shown = shown.substring(shown.offsetByCodePoints(0, 1));
			}
			boolean caret = active && System.currentTimeMillis() / 500 % 2 == 0;
			fieldText.draw(graphics, shown, this.fieldX + 6, textY, palette.text(), false);
			if (caret) {
				int caretX = this.fieldX + 6 + fieldText.width(shown) + 1;
				graphics.fill(caretX, textY - 1, caretX + 1, textY + fieldText.lineHeight() - 1, palette.text());
			}
		}
		this.save.render(graphics, fieldText, palette, "+ Save", palette.text(),
				this.fieldX + this.fieldWidth + GAP, top, BUTTON_WIDTH, FIELD_HEIGHT, mouseX, mouseY);
		Draw.fill(graphics, x + INSET, y + HEIGHT - 2, x + width - INSET, y + HEIGHT - 1, palette.button());
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (this.save.press(mouseX, mouseY, button)) {
			return true;
		}
		if (button == 0 && isOver(this.fieldX, this.fieldY, this.fieldWidth, FIELD_HEIGHT, mouseX, mouseY)) {
			TextFocus.focus(this);
			return true;
		}
		return false;
	}

	@Override
	public void mouseReleased() {
		if (this.save.release()) {
			submit();
		}
	}

	private void submit() {
		Presets.create(this.name);
		this.name = "";
		if (TextFocus.has(this)) {
			TextFocus.clear();
		}
	}

	@Override
	public void type(String text) {
		if (this.name.codePointCount(0, this.name.length()) < Presets.MAX_NAME_LENGTH) {
			this.name += text;
		}
	}

	@Override
	public void key(int key, int modifiers) {
		switch (key) {
			case GLFW.GLFW_KEY_BACKSPACE -> {
				boolean all = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
				this.name = all || this.name.isEmpty() ? "" : this.name.substring(0, this.name.offsetByCodePoints(this.name.length(), -1));
			}
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> submit();
			case GLFW.GLFW_KEY_ESCAPE -> TextFocus.clear();
			default -> {
			}
		}
	}

	@Override
	public void blur() {
	}
}
