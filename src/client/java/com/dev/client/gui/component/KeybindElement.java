package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public class KeybindElement extends SettingElement {
	private static final String CLEAR = "[Clear]";
	private static final String LISTENING = "...";
	private static final int GAP = 4;

	private static KeybindElement listening;

	private final KeybindSetting setting;

	public KeybindElement(KeybindSetting setting) {
		super(setting);
		this.setting = setting;
	}

	public static boolean handleKey(int key) {
		if (listening == null) {
			return false;
		}
		if (key != GLFW.GLFW_KEY_ESCAPE) {
			listening.setting.set(key);
		}
		listening = null;
		return true;
	}

	public static void cancelListening() {
		listening = null;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		boolean rowHovered = isOver(x, y, width, HEIGHT, mouseX, mouseY);
		drawLabel(graphics, text, palette, x, y, rowHovered);

		int clearX = clearX(text, x, width);
		boolean clearHovered = isOver(clearX, y, text.width(CLEAR), HEIGHT, mouseX, mouseY);
		text.draw(graphics, CLEAR, clearX, textY(text, y, HEIGHT), clearHovered ? palette.accent() : palette.subtext0(), false);

		boolean active = listening == this;
		int maxValueWidth = clearX - GAP - (x + INSET + text.width(label()) + GAP * 2);
		String value = trim(text, active ? LISTENING : this.setting.keyName(), maxValueWidth);
		int valueRight = clearX - GAP;
		int valueLeft = valueRight - text.width(value);
		boolean valueHovered = rowHovered && !clearHovered;
		Draw.fill(graphics, valueLeft - 2, y + 2, valueRight + 2, y + HEIGHT - 2, active || valueHovered ? palette.buttonHover() : palette.button());
		text.draw(graphics, value, valueLeft, textY(text, y, HEIGHT), active ? palette.accent() : palette.text(), false);
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button != 0 || !isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			return false;
		}
		TextRenderer text = guiText();
		int clearX = clearX(text, x, width);
		if (isOver(clearX, y, text.width(CLEAR), HEIGHT, mouseX, mouseY)) {
			this.setting.clear();
			listening = null;
		} else {
			listening = this;
		}
		return true;
	}

	private static int clearX(TextRenderer text, int x, int width) {
		return x + width - INSET + 2 - text.width(CLEAR);
	}

	private static String trim(TextRenderer text, String value, int maxWidth) {
		if (text.width(value) <= maxWidth) {
			return value;
		}
		String result = value;
		while (!result.isEmpty() && text.width(result + "…") > maxWidth) {
			result = result.substring(0, result.length() - 1);
		}
		return result + "…";
	}
}
