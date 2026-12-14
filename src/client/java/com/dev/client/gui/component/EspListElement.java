package com.dev.client.gui.component;

import com.dev.client.gui.ClickGuiScreen;
import com.dev.client.gui.Draw;
import com.dev.client.gui.ListPickerScreen;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.setting.EspListSetting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class EspListElement<T> extends SettingElement {
	private static final int ROW = 16;
	private static final int ICON = 12;
	private static final int PILL_HEIGHT = 11;
	private static final int PILL_PADDING = 4;
	private static final int BOX = 7;
	private static final int SPACING = 3;
	private static final String ADD = "+ Add";
	private static final String EDIT = "Edit";
	private static final String REMOVE = "Remove";
	private static final String EVERYTHING_ELSE = "Everything else";

	private final EspListSetting<T> setting;

	public EspListElement(EspListSetting<T> setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	public int height() {
		return HEIGHT + (this.setting.isWhitelist() ? 0 : ROW) + this.setting.get().size() * ROW;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, false);
		int right = x + width - INSET + 2;
		int addWidth = pillWidth(text, ADD);
		int pillY = y + (HEIGHT - PILL_HEIGHT) / 2;
		drawPill(graphics, text, palette, ADD, right - addWidth, pillY, addWidth, true, mouseX, mouseY);
		String count = this.setting.get().size() + " listed";
		text.draw(graphics, count, right - addWidth - SPACING - text.width(count), textY(text, y, HEIGHT), palette.overlay0(), false);

		int rowY = y + HEIGHT;
		if (!this.setting.isWhitelist()) {
			renderRow(graphics, text, palette, x, rowY, width, ItemStack.EMPTY, EVERYTHING_ELSE, null, mouseX, mouseY);
			rowY += ROW;
		}
		for (Entry<T> entry : entries()) {
			renderRow(graphics, text, palette, x, rowY, width, entry.icon(), entry.name(), entry.value(), mouseX, mouseY);
			rowY += ROW;
		}
	}

	private void renderRow(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, ItemStack icon, String name, T value,
			int mouseX, int mouseY) {
		boolean hovered = isOver(x, y, width, ROW, mouseX, mouseY);
		if (hovered) {
			Draw.fill(graphics, x, y, x + width, y + ROW, Theme.withAlpha(palette.button(), 0x40));
		}
		int left = x + INSET;
		if (!icon.isEmpty()) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(left, y + (ROW - ICON) / 2.0F);
			graphics.pose().scale(ICON / 16.0F, ICON / 16.0F);
			graphics.renderItem(icon, 0, 0);
			graphics.pose().popMatrix();
			left += ICON + SPACING;
		}
		Controls controls = controls(text, x, y, width, value);
		int nameRoom = controls.start() - SPACING - left;
		String shown = name;
		while (shown.length() > 1 && text.width(shown) > nameRoom) {
			shown = shown.substring(0, shown.length() - 1);
		}
		boolean enabled = value == null || this.setting.isEnabled(value);
		text.draw(graphics, shown.equals(name) ? name : shown + "…", left, textY(text, y, ROW), enabled ? palette.text() : palette.overlay0(), false);

		int pillY = y + (ROW - PILL_HEIGHT) / 2;
		if (controls.removeX() >= 0) {
			drawPill(graphics, text, palette, Lang.get(REMOVE), controls.removeX(), pillY, pillWidth(text, Lang.get(REMOVE)), false, mouseX, mouseY);
		}
		if (controls.editX() >= 0) {
			drawPill(graphics, text, palette, Lang.get(EDIT), controls.editX(), pillY, pillWidth(text, Lang.get(EDIT)), false, mouseX, mouseY);
		}
		if (controls.switchX() >= 0) {
			int boxY = y + (ROW - BOX) / 2;
			graphics.renderOutline(controls.switchX(), boxY, BOX, BOX, palette.surface2());
			if (enabled) {
				graphics.fill(controls.switchX() + 1, boxY + 1, controls.switchX() + BOX - 1, boxY + BOX - 1, palette.accent());
			}
		}
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button != 0 || !isOver(x, y, width, height(), mouseX, mouseY)) {
			return false;
		}
		TextRenderer text = guiText();
		int right = x + width - INSET + 2;
		int addWidth = pillWidth(text, ADD);
		if (isOver(right - addWidth, y + (HEIGHT - PILL_HEIGHT) / 2, addWidth, PILL_HEIGHT, mouseX, mouseY)) {
			Minecraft mc = Minecraft.getInstance();
			mc.setScreen(new ListPickerScreen<>(this.setting, Lang.get("Choose") + " " + this.setting.displayName(), mc.screen));
			return true;
		}
		int rowY = y + HEIGHT;
		if (!this.setting.isWhitelist()) {
			Controls controls = controls(text, x, rowY, width, null);
			if (clicked(text, controls.editX(), Lang.get(EDIT), rowY, mouseX, mouseY)) {
				ClickGuiScreen.openLook(this.setting.displayName() + ": " + Lang.get(EVERYTHING_ELSE), this.setting.defaultLook());
			}
			rowY += ROW;
		}
		for (Entry<T> entry : entries()) {
			if (mouseY >= rowY && mouseY < rowY + ROW) {
				Controls controls = controls(text, x, rowY, width, entry.value());
				if (clicked(text, controls.removeX(), Lang.get(REMOVE), rowY, mouseX, mouseY)) {
					ClickGuiScreen.closeLook(this.setting.look(entry.value()));
					this.setting.toggle(entry.value());
				} else if (clicked(text, controls.editX(), Lang.get(EDIT), rowY, mouseX, mouseY)) {
					ClickGuiScreen.openLook(entry.name(), this.setting.look(entry.value()));
				} else if (controls.switchX() >= 0 && isOver(controls.switchX() - 2, rowY, BOX + 4, ROW, mouseX, mouseY)) {
					this.setting.setEnabled(entry.value(), !this.setting.isEnabled(entry.value()));
				}
				return true;
			}
			rowY += ROW;
		}
		return true;
	}

	private boolean clicked(TextRenderer text, int pillX, String label, int rowY, double mouseX, double mouseY) {
		return pillX >= 0 && isOver(pillX, rowY + (ROW - PILL_HEIGHT) / 2, pillWidth(text, label), PILL_HEIGHT, mouseX, mouseY);
	}

	private Controls controls(TextRenderer text, int x, int y, int width, T value) {
		int right = x + width - INSET + 2;
		if (value == null) {
			int editX = right - pillWidth(text, Lang.get(EDIT));
			return new Controls(-1, editX, -1, editX);
		}
		int removeX = right - pillWidth(text, Lang.get(REMOVE));
		int editX = this.setting.isWhitelist() ? removeX - SPACING - pillWidth(text, Lang.get(EDIT)) : -1;
		int switchX = (editX >= 0 ? editX : removeX) - SPACING - 2 - BOX;
		return new Controls(removeX, editX, switchX, switchX);
	}

	private List<Entry<T>> entries() {
		List<Entry<T>> entries = new ArrayList<>();
		for (T value : this.setting.get()) {
			ItemStack icon = ListPickerScreen.icon(value);
			entries.add(new Entry<>(value, icon, ListPickerScreen.name(value, icon)));
		}
		entries.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
		return entries;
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

	private record Entry<T>(T value, ItemStack icon, String name) {
	}

	private record Controls(int removeX, int editX, int switchX, int start) {
	}
}
