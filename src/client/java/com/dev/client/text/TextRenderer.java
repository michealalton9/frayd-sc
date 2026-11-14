package com.dev.client.text;

import com.dev.client.hud.HudSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class TextRenderer {
	private static final TextRenderer VANILLA = new TextRenderer(null, FontWeight.REGULAR, 1.0F);

	private final FraydFont font;
	private final FontWeight weight;
	private final float scale;

	private TextRenderer(FraydFont font, FontWeight weight, float scale) {
		this.font = font;
		this.weight = weight;
		this.scale = scale;
	}

	public static TextRenderer of(FraydFont font, FontWeight weight) {
		return new TextRenderer(font, weight, 1.0F);
	}

	public TextRenderer scaled(float factor) {
		return factor == 1.0F ? this : new TextRenderer(this.font, this.weight, this.scale * factor);
	}

	public static TextRenderer gui() {
		return HudSettings.CUSTOM_FONT.get() ? of(HudSettings.FONT.get(), HudSettings.FONT_THICKNESS.get()) : VANILLA;
	}

	public static TextRenderer hud() {
		return HudSettings.CUSTOM_HUD_FONT.get() ? of(HudSettings.HUD_FONT.get(), HudSettings.HUD_FONT_THICKNESS.get()) : VANILLA;
	}

	public int lineHeight() {
		return scaled(mcFont().lineHeight);
	}

	public int width(String text) {
		return scaled(this.font == null ? mcFont().width(text) : mcFont().width(styled(text)));
	}

	public void draw(GuiGraphics graphics, String text, int x, int y, int color, boolean shadow) {
		if (this.scale == 1.0F) {
			drawUnscaled(graphics, text, x, y, color, shadow);
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(this.scale, this.scale);
		drawUnscaled(graphics, text, 0, 0, color, shadow);
		graphics.pose().popMatrix();
	}

	private void drawUnscaled(GuiGraphics graphics, String text, int x, int y, int color, boolean shadow) {
		if (this.font == null) {
			graphics.drawString(mcFont(), text, x, y, color, shadow);
		} else {
			graphics.drawString(mcFont(), styled(text), x, y, color, shadow);
		}
	}

	private int scaled(int size) {
		return this.scale == 1.0F ? size : (int) Math.ceil(size * this.scale);
	}

	private Component styled(String text) {
		return Component.literal(text).withStyle(this.font.style(this.weight));
	}

	private static Font mcFont() {
		return Minecraft.getInstance().font;
	}
}
