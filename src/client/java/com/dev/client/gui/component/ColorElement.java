package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.setting.ColorSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;

public class ColorElement extends SettingElement implements TextFocus.Target {
	private static final int SWATCH = 9;
	private static final int SV_HEIGHT = 40;
	private static final int BAR_HEIGHT = 6;
	private static final int GAP = 3;
	private static final int PICKER_HEIGHT = 2 + SV_HEIGHT + GAP + BAR_HEIGHT + GAP + BAR_HEIGHT + GAP + 9 + 3;
	private static final int ALPHA_ROW = BAR_HEIGHT + GAP;
	private static final int MAX_INPUT = 16;
	private static final String ALLOWED = "0123456789abcdefABCDEF#, ";

	private final ColorSetting setting;
	private boolean open;
	private Drag drag = Drag.NONE;
	private float hue;
	private float saturation;
	private float brightness;
	private int alpha;
	private int shownArgb;
	private final EditableText editor = new EditableText(MAX_INPUT, ALLOWED);
	private boolean selecting;
	private int visibleStart;
	private int textLeft;
	private TextRenderer fieldText;
	private int fieldX;
	private int fieldY;
	private int fieldWidth;
	private int fieldHeight;

	public ColorElement(ColorSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	public int height() {
		return HEIGHT + (this.open ? PICKER_HEIGHT - (this.setting.isOpaque() ? ALPHA_ROW : 0) : 0);
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, isOver(x, y, width, HEIGHT, mouseX, mouseY));

		int pencilX = pencilX(x, width);
		int swatchX = pencilX - SWATCH - 2;
		int boxY = y + (HEIGHT - SWATCH) / 2;
		graphics.fill(swatchX, boxY, swatchX + SWATCH, boxY + SWATCH, this.setting.get());
		graphics.renderOutline(swatchX, boxY, SWATCH, SWATCH, palette.surface2());

		boolean pencilHovered = isOver(pencilX, boxY, SWATCH, SWATCH, mouseX, mouseY);
		Draw.fill(graphics, pencilX, boxY, pencilX + SWATCH, boxY + SWATCH, this.open || pencilHovered ? palette.buttonHover() : palette.button());
		text.draw(graphics, "✎", pencilX + 1, boxY + 1, this.open ? palette.accent() : palette.text(), false);

		if (this.open) {
			if (this.setting.get() != this.shownArgb) {
				loadFromSetting();
			}
			renderPicker(graphics, text, palette, x, y + HEIGHT, width, mouseX, mouseY);
		}
	}

	private void renderPicker(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int top, int width, int mouseX, int mouseY) {
		int left = x + INSET;
		int pickerWidth = width - INSET * 2 + 2;
		int svY = top + 2;
		int hueY = svY + SV_HEIGHT + GAP;
		int alphaY = hueY + BAR_HEIGHT + GAP;
		int hexY = this.setting.isOpaque() ? alphaY : alphaY + BAR_HEIGHT + GAP;

		applyDrag(left, pickerWidth, svY, mouseX, mouseY);

		for (int i = 0; i < pickerWidth; i++) {
			float s = i / (float) (pickerWidth - 1);
			int topColor = 0xFF000000 | Color.HSBtoRGB(this.hue, s, 1.0F);
			graphics.fillGradient(left + i, svY, left + i + 1, svY + SV_HEIGHT, topColor, 0xFF000000);
		}
		int markerX = left + Math.round(this.saturation * (pickerWidth - 1));
		int markerY = svY + Math.round((1.0F - this.brightness) * (SV_HEIGHT - 1));
		graphics.renderOutline(markerX - 2, markerY - 2, 5, 5, 0xFFFFFFFF);

		for (int i = 0; i < pickerWidth; i++) {
			int color = 0xFF000000 | Color.HSBtoRGB(i / (float) pickerWidth, 1.0F, 1.0F);
			graphics.fill(left + i, hueY, left + i + 1, hueY + BAR_HEIGHT, color);
		}
		drawBarMarker(graphics, left + Math.round(this.hue * (pickerWidth - 1)), hueY);

		if (this.setting.isOpaque()) {
			renderField(graphics, text, palette, left, hexY, pickerWidth, mouseX, mouseY);
			return;
		}
		int rgb = Color.HSBtoRGB(this.hue, this.saturation, this.brightness);
		for (int i = 0; i < pickerWidth; i += 3) {
			int checker = (i / 3) % 2 == 0 ? palette.surface1() : palette.surface2();
			graphics.fill(left + i, alphaY, Math.min(left + i + 3, left + pickerWidth), alphaY + BAR_HEIGHT, checker);
		}
		for (int i = 0; i < pickerWidth; i++) {
			int a = Math.round(255.0F * i / (pickerWidth - 1));
			graphics.fill(left + i, alphaY, left + i + 1, alphaY + BAR_HEIGHT, Theme.withAlpha(rgb, a));
		}
		drawBarMarker(graphics, left + Math.round(this.alpha / 255.0F * (pickerWidth - 1)), alphaY);

		String alphaText = Math.round(this.alpha / 2.55F) + "%";
		text.draw(graphics, alphaText, left + pickerWidth - text.width(alphaText), hexY, palette.subtext0(), false);
		renderField(graphics, text, palette, left, hexY, pickerWidth - text.width("100%") - 4, mouseX, mouseY);
	}

	private void renderField(GuiGraphics graphics, TextRenderer text, Palette palette, int left, int hexY, int width, int mouseX, int mouseY) {
		this.fieldX = left - 2;
		this.fieldY = hexY - 2;
		this.fieldWidth = width;
		this.fieldHeight = text.lineHeight() + 3;
		boolean typing = TextFocus.has(this);
		boolean hovered = isOver(this.fieldX, this.fieldY, this.fieldWidth, this.fieldHeight, mouseX, mouseY);
		if (typing) {
			Draw.fill(graphics, this.fieldX, this.fieldY, this.fieldX + this.fieldWidth, this.fieldY + this.fieldHeight, palette.crust());
		}
		if (typing || hovered) {
			graphics.renderOutline(this.fieldX, this.fieldY, this.fieldWidth, this.fieldHeight, typing ? palette.accent() : palette.surface1());
		}
		String full = typing ? this.editor.text() : hex();
		this.textLeft = left;
		this.fieldText = text;
		if (typing && this.selecting) {
			this.editor.moveCaret(this.editor.indexAt(text, this.visibleStart, mouseX - left), true);
		}
		int start = 0;
		while (start < full.length() && text.width(full.substring(start)) > this.fieldWidth - 4
				&& (!typing || start < this.editor.caret())) {
			start++;
		}
		this.visibleStart = start;
		String shown = full.substring(start);
		if (typing && this.editor.hasSelection()) {
			int from = Math.clamp(this.editor.selectionStart() - start, 0, shown.length());
			int to = Math.clamp(this.editor.selectionEnd() - start, 0, shown.length());
			graphics.fill(left + text.width(shown.substring(0, from)), hexY - 1, left + text.width(shown.substring(0, to)),
					hexY + text.lineHeight() - 1, Theme.withAlpha(palette.accent(), 0x70));
		}
		text.draw(graphics, shown, left, hexY, palette.text(), false);
		if (typing && !this.editor.hasSelection() && System.currentTimeMillis() / 500 % 2 == 0) {
			int caretX = left + text.width(shown.substring(0, Math.clamp(this.editor.caret() - start, 0, shown.length())));
			graphics.fill(caretX, hexY - 1, caretX + 1, hexY + text.lineHeight() - 1, palette.text());
		}
	}

	private void applyDrag(int left, int pickerWidth, int svY, int mouseX, int mouseY) {
		if (this.drag == Drag.NONE) {
			return;
		}
		float fx = Math.clamp((mouseX - left) / (float) (pickerWidth - 1), 0.0F, 1.0F);
		switch (this.drag) {
			case SATURATION_BRIGHTNESS -> {
				this.saturation = fx;
				this.brightness = 1.0F - Math.clamp((mouseY - svY) / (float) (SV_HEIGHT - 1), 0.0F, 1.0F);
			}
			case HUE -> this.hue = fx;
			case ALPHA -> this.alpha = Math.round(fx * 255.0F);
			default -> {
			}
		}
		int rgb = Color.HSBtoRGB(this.hue, this.saturation, this.brightness) & 0xFFFFFF;
		this.setting.set((this.alpha << 24) | rgb);
		this.shownArgb = this.setting.get();
	}

	private static void drawBarMarker(GuiGraphics graphics, int markerX, int barY) {
		graphics.fill(markerX - 1, barY - 1, markerX + 2, barY + BAR_HEIGHT + 1, 0xFF000000);
		graphics.fill(markerX, barY - 1, markerX + 1, barY + BAR_HEIGHT + 1, 0xFFFFFFFF);
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		int pencilX = pencilX(x, width);
		int boxY = y + (HEIGHT - SWATCH) / 2;
		if (isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			if (button == 0 && isOver(pencilX - SWATCH - 2, boxY, SWATCH * 2 + 2, SWATCH, mouseX, mouseY)) {
				this.open = !this.open;
				if (this.open) {
					loadFromSetting();
				}
			}
			return true;
		}
		if (!this.open || button != 0) {
			return this.open && isOver(x, y, width, height(), mouseX, mouseY);
		}

		int left = x + INSET;
		int pickerWidth = width - INSET * 2 + 2;
		int svY = y + HEIGHT + 2;
		int hueY = svY + SV_HEIGHT + GAP;
		int alphaY = hueY + BAR_HEIGHT + GAP;
		if (isOver(this.fieldX, this.fieldY, this.fieldWidth, this.fieldHeight, mouseX, mouseY)) {
			boolean typing = TextFocus.has(this);
			TextFocus.focus(this);
			if (!typing) {
				this.editor.set(hex());
				this.editor.selectAll();
			} else if (this.fieldText != null) {
				this.editor.moveCaret(this.editor.indexAt(this.fieldText, this.visibleStart, mouseX - this.textLeft), false);
				this.selecting = true;
			}
		} else if (isOver(left, svY, pickerWidth, SV_HEIGHT, mouseX, mouseY)) {
			this.drag = Drag.SATURATION_BRIGHTNESS;
		} else if (isOver(left, hueY - 1, pickerWidth, BAR_HEIGHT + 2, mouseX, mouseY)) {
			this.drag = Drag.HUE;
		} else if (!this.setting.isOpaque() && isOver(left, alphaY - 1, pickerWidth, BAR_HEIGHT + 2, mouseX, mouseY)) {
			this.drag = Drag.ALPHA;
		}
		return isOver(x, y, width, height(), mouseX, mouseY);
	}

	@Override
	public void mouseReleased() {
		this.drag = Drag.NONE;
		this.selecting = false;
	}

	@Override
	public void type(String text) {
		if (this.editor.insert(text)) {
			applyInput();
		}
	}

	@Override
	public void key(int key, int modifiers) {
		switch (key) {
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_ESCAPE -> TextFocus.clear();
			default -> {
				if (this.editor.key(key, modifiers)) {
					applyInput();
				}
			}
		}
	}

	@Override
	public void blur() {
		this.editor.set("");
		this.selecting = false;
	}

	private void applyInput() {
		Integer rgb = parseColor(this.editor.text());
		if (rgb != null) {
			this.setting.set((this.setting.get() & 0xFF000000) | rgb);
		}
	}

	private static Integer parseColor(String input) {
		String trimmed = input.strip();
		if (trimmed.isEmpty()) {
			return null;
		}
		if (trimmed.contains(" ") || trimmed.contains(",")) {
			String[] parts = trimmed.split("[\\s,]+");
			if (parts.length != 3) {
				return null;
			}
			int rgb = 0;
			for (String part : parts) {
				if (!part.matches("\\d{1,3}") || Integer.parseInt(part) > 255) {
					return null;
				}
				rgb = rgb << 8 | Integer.parseInt(part);
			}
			return rgb;
		}
		String hex = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
		if (hex.isEmpty() || hex.length() > 6 || !hex.matches("[0-9a-fA-F]+")) {
			return null;
		}
		return Integer.parseInt((hex + "000000").substring(0, 6), 16);
	}

	private String hex() {
		return String.format("#%06X", this.setting.get() & 0xFFFFFF);
	}

	private void loadFromSetting() {
		int argb = this.setting.get();
		float[] hsb = Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
		this.hue = hsb[0];
		this.saturation = hsb[1];
		this.brightness = hsb[2];
		this.alpha = this.setting.isOpaque() ? 0xFF : (argb >>> 24) & 0xFF;
		this.shownArgb = argb;
	}

	private static int pencilX(int x, int width) {
		return x + width - INSET + 2 - SWATCH;
	}

	private enum Drag {
		NONE,
		SATURATION_BRIGHTNESS,
		HUE,
		ALPHA
	}
}
