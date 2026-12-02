package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.WorldUi;
import com.dev.client.setting.NumberSetting;
import com.dev.client.text.TextRenderer;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

public class NumberElement extends SettingElement {
	private static NumberElement focused;

	private final NumberSetting setting;
	private boolean dragging;

	public NumberElement(NumberSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		int trackX = x + INSET;
		int trackWidth = width - INSET * 2;
		if (this.dragging) {
			this.setting.setFraction((preciseMouseX(graphics) - trackX) / trackWidth);
		}

		int filled = (int) Math.round(trackWidth * this.setting.fraction());
		int trackY = y + HEIGHT - 3;
		Draw.fill(graphics, trackX, trackY, trackX + trackWidth, trackY + 2, palette.button());
		Draw.fill(graphics, trackX, trackY, trackX + filled, trackY + 2, palette.accent());
		int knobX = Math.min(trackX + filled, trackX + trackWidth - 1);
		graphics.fill(knobX - 1, trackY - 1, knobX + 2, trackY + 3, this.dragging || focused == this ? palette.text() : palette.accent());

		drawLabel(graphics, text, palette, x, y - 2, this.dragging || isOver(x, y, width, HEIGHT, mouseX, mouseY));
		drawRight(graphics, text, this.setting.display(), x, y - 2, width, palette.text());
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button == 0 && isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			this.dragging = true;
			focused = this;
			return true;
		}
		return false;
	}

	@Override
	public void mouseReleased() {
		this.dragging = false;
	}

	public static boolean handleKey(int key) {
		if (focused == null || !focused.isVisible()) {
			return false;
		}
		int direction = key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_UP ? 1
				: key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_DOWN ? -1 : 0;
		if (direction == 0) {
			return false;
		}
		focused.setting.set(focused.setting.get() + focused.setting.step() * direction);
		return true;
	}

	public static void clearFocus() {
		focused = null;
	}

	private static double preciseMouseX(GuiGraphics graphics) {
		Minecraft mc = Minecraft.getInstance();
		Window window = mc.getWindow();
		float guiX = (float) (WorldUi.isDrawing() ? WorldUi.pointerX() : mc.mouseHandler.getScaledXPos(window));
		float guiY = (float) (WorldUi.isDrawing() ? WorldUi.pointerY() : mc.mouseHandler.getScaledYPos(window));
		return new Matrix3x2f(graphics.pose()).invert().transformPosition(guiX, guiY, new Vector2f()).x;
	}
}
