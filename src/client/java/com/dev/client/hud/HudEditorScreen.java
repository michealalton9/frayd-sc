package com.dev.client.hud;

import com.dev.client.config.FraydConfig;
import com.dev.client.gui.GridOverlay;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class HudEditorScreen extends Screen {
	private final Screen parent;
	private List<HudManager.Placed> placed = List.of();
	private HudComponent dragging;
	private int dragOffsetX;
	private int dragOffsetY;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("Edit HUD Placement"));
		this.parent = parent;
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics = OverlayRenderer.gui(graphics);
		graphics.fill(0, 0, this.width, this.height, Theme.withAlpha(Palette.current().crust(), 0x40));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics = OverlayRenderer.gui(graphics);
		super.render(graphics, mouseX, mouseY, partialTick);
		Palette palette = Palette.current();
		GridOverlay.render(graphics, this.width, this.height, palette);

		this.placed = HudManager.layout(this.width, this.height, true);
		if (this.dragging != null) {
			moveDragged(mouseX, mouseY);
			this.placed = HudManager.layout(this.width, this.height, true);
		}

		if (this.placed.isEmpty()) {
			TextRenderer text = TextRenderer.gui();
			String message = Lang.get("No on-screen HUD enabled");
			text.draw(graphics, message, (this.width - text.width(message)) / 2, this.height / 2, palette.subtext0(), false);
			return;
		}

		for (HudManager.Placed entry : this.placed) {
			HudManager.Rect rect = entry.rect();
			boolean active = entry.component() == this.dragging || (this.dragging == null && rect.contains(mouseX, mouseY));
			graphics.fill(rect.x() - 1, rect.y() - 1, rect.x() + rect.width() + 1, rect.y() + rect.height() + 1,
					Theme.withAlpha(palette.base(), 0x80));
			graphics.renderOutline(rect.x() - 2, rect.y() - 2, rect.width() + 4, rect.height() + 4,
					active ? palette.accent() : palette.surface2());
		}
		HudManager.render(graphics, this.placed);
	}

	private void moveDragged(int mouseX, int mouseY) {
		HudManager.Rect current = null;
		List<HudManager.Rect> others = new ArrayList<>();
		for (HudManager.Placed entry : this.placed) {
			if (entry.component() == this.dragging) {
				current = entry.rect();
			} else {
				others.add(entry.rect());
			}
		}
		if (current == null) {
			return;
		}
		HudManager.Rect wanted = new HudManager.Rect(mouseX - this.dragOffsetX, mouseY - this.dragOffsetY, current.width(), current.height());
		HudManager.Rect spot = HudManager.nearestFree(wanted, others, this.width, this.height);
		HudManager.setPosition(this.dragging, spot, this.width, this.height);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			for (int i = this.placed.size() - 1; i >= 0; i--) {
				HudManager.Placed entry = this.placed.get(i);
				if (entry.rect().contains(event.x(), event.y())) {
					this.dragging = entry.component();
					this.dragOffsetX = (int) event.x() - entry.rect().x();
					this.dragOffsetY = (int) event.y() - entry.rect().y();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.dragging = null;
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public void removed() {
		this.dragging = null;
		FraydConfig.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
