package com.dev.client.gui.component;

import com.dev.client.config.Presets.Preset;
import com.dev.client.config.Presets;
import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

public class PresetElement extends GuiElement {
	private static final int HEIGHT = 52;
	private static final int MARGIN_X = 6;
	private static final int MARGIN_Y = 3;
	private static final int PADDING = 7;
	private static final int BAR_WIDTH = 2;
	private static final int BUTTON_HEIGHT = 12;
	private static final int BUTTON_GAP = 4;
	private static final float SUBTITLE_SCALE = 0.7F;
	private static final float TAG_SCALE = 0.6F;
	private static final float BUTTON_TEXT_SCALE = 0.75F;
	private static final String[] DELETE_LABELS = {"Delete", "U Sure?", "100%?"};
	private static final int DANGER = 0xFFF38BA8;
	private static final long DELETE_RESET_MILLIS = 3000;
	private static final long DONE_MILLIS = 1000;
	private static final long DAY_MILLIS = 86_400_000L;

	private final Preset preset;
	private final ReleaseButton apply = new ReleaseButton(true);
	private final ReleaseButton update = new ReleaseButton();
	private final ReleaseButton delete = new ReleaseButton();
	private int deleteStage;
	private long lastDeleteClick;
	private long appliedAt;
	private long updatedAt;

	public PresetElement(Preset preset) {
		this.preset = preset;
	}

	@Override
	public int height() {
		return HEIGHT;
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		long now = System.currentTimeMillis();
		if (this.deleteStage > 0 && now - this.lastDeleteClick > DELETE_RESET_MILLIS) {
			this.deleteStage = 0;
		}
		int cardX = x + MARGIN_X;
		int cardY = y + MARGIN_Y;
		int cardWidth = width - MARGIN_X * 2;
		int cardHeight = HEIGHT - MARGIN_Y * 2;
		boolean hovered = isOver(cardX, cardY, cardWidth, cardHeight, mouseX, mouseY);
		Presets.Status status = Presets.status(this.preset);
		Draw.roundedRect(graphics, cardX, cardY, cardWidth, cardHeight, Theme.withAlpha(palette.button(), hovered ? 0x90 : 0x55));
		if (status != Presets.Status.NONE) {
			Draw.fill(graphics, cardX, cardY + 4, cardX + BAR_WIDTH, cardY + cardHeight - 4,
					status == Presets.Status.ACTIVE ? palette.accent() : palette.disabled());
		}

		int left = cardX + PADDING;
		int right = cardX + cardWidth - PADDING;
		int tagWidth = renderTag(graphics, text, palette, status, right, cardY + 5);
		int nameRoom = right - left - (tagWidth > 0 ? tagWidth + 4 : 0);
		String name = this.preset.name();
		TextRenderer nameText = text.width(name) > nameRoom ? text.scaled((float) nameRoom / text.width(name)) : text;
		nameText.draw(graphics, name, left, cardY + 5, palette.text(), false);

		TextRenderer small = text.scaled(SUBTITLE_SCALE);
		small.draw(graphics, subtitle(now), left, cardY + 5 + text.lineHeight() + 2, palette.overlay0(), false);

		TextRenderer buttonText = text.scaled(BUTTON_TEXT_SCALE);
		int buttonY = cardY + cardHeight - PADDING + 2 - BUTTON_HEIGHT;
		int buttonWidth = (right - left - BUTTON_GAP * 2) / 3;
		int updateX = left + buttonWidth + BUTTON_GAP;
		int deleteX = updateX + buttonWidth + BUTTON_GAP;
		this.apply.render(graphics, buttonText, palette, now - this.appliedAt < DONE_MILLIS ? Lang.get("Applied!") : Lang.get("Apply"),
				palette.text(), left, buttonY, buttonWidth, BUTTON_HEIGHT, mouseX, mouseY);
		this.update.render(graphics, buttonText, palette, now - this.updatedAt < DONE_MILLIS ? Lang.get("Updated!") : Lang.get("Update"),
				palette.text(), updateX, buttonY, buttonWidth, BUTTON_HEIGHT, mouseX, mouseY);
		this.delete.render(graphics, buttonText, palette, Lang.get(DELETE_LABELS[this.deleteStage]),
				this.deleteStage == 0 ? palette.text() : DANGER, deleteX, buttonY, right - deleteX, BUTTON_HEIGHT, mouseX, mouseY);
	}

	private static int renderTag(GuiGraphics graphics, TextRenderer text, Palette palette, Presets.Status status, int right, int top) {
		if (status == Presets.Status.NONE) {
			return 0;
		}
		String label = Lang.get(status == Presets.Status.ACTIVE ? "ACTIVE" : "MODIFIED");
		int color = status == Presets.Status.ACTIVE ? palette.accent() : palette.disabled();
		TextRenderer tag = text.scaled(TAG_SCALE);
		int width = tag.width(label) + 6;
		int height = tag.lineHeight() + 3;
		Draw.roundedRect(graphics, right - width, top, width, height, height / 2.0F, Theme.withAlpha(color, 0x40));
		tag.draw(graphics, label, right - width + 3, top + 2, color, false);
		return width;
	}

	private String subtitle(long now) {
		int on = this.preset.modulesOn();
		String modules = on + " " + Lang.get(on == 1 ? "module on" : "modules on");
		long savedAt = this.preset.savedAt();
		return savedAt <= 0 ? modules : modules + " · " + age(now - savedAt);
	}

	private static String age(long millis) {
		long days = millis / DAY_MILLIS;
		if (days < 1) {
			return Lang.get("today");
		}
		if (days < 2) {
			return Lang.get("yesterday");
		}
		if (days < 14) {
			return days + " " + Lang.get("days ago");
		}
		if (days < 60) {
			return days / 7 + " " + Lang.get("weeks ago");
		}
		return days / 30 + " " + Lang.get("months ago");
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		return this.apply.press(mouseX, mouseY, button) || this.update.press(mouseX, mouseY, button)
				|| this.delete.press(mouseX, mouseY, button);
	}

	@Override
	public void mouseReleased() {
		long now = System.currentTimeMillis();
		if (this.apply.release()) {
			Presets.apply(this.preset);
			this.appliedAt = now;
		}
		if (this.update.release()) {
			Presets.update(this.preset);
			this.updatedAt = now;
		}
		if (this.delete.release()) {
			this.lastDeleteClick = now;
			if (++this.deleteStage >= DELETE_LABELS.length) {
				this.deleteStage = 0;
				Presets.delete(this.preset);
			}
		}
	}
}
