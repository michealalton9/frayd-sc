package com.dev.client.gui.component;

import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.setting.AimRegionSetting;
import com.dev.client.setting.AimRegionSetting.Point;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

public class AimRegionElement extends SettingElement {
	private static final int SCALE = 2;
	private static final int MODEL_WIDTH = 16 * SCALE;
	private static final int MODEL_HEIGHT = 32 * SCALE;
	private static final int PADDING = 4;
	private static final int GRAB_RADIUS = 3;
	private static final int DRAG_THRESHOLD = 2;

	private final AimRegionSetting setting;
	private int dragIndex = -1;
	private boolean moved;
	private double pressX;
	private double pressY;

	public AimRegionElement(AimRegionSetting setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	public int height() {
		return HEIGHT + MODEL_HEIGHT + PADDING * 2;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		drawLabel(graphics, text, palette, x, y, isOver(x, y, width, height(), mouseX, mouseY));
		drawRight(graphics, text, this.setting.points().size() + "/" + AimRegionSetting.MAX_POINTS, x, y, width, palette.subtext0());

		int left = modelLeft(x, width);
		int top = modelTop(y);
		if (this.dragIndex >= 0) {
			if (Math.abs(mouseX - this.pressX) > DRAG_THRESHOLD || Math.abs(mouseY - this.pressY) > DRAG_THRESHOLD) {
				this.moved = true;
			}
			if (this.moved && this.dragIndex < this.setting.points().size()) {
				this.setting.move(this.dragIndex, toPoint(mouseX, mouseY, left, top));
			}
		}

		drawSilhouette(graphics, palette, left, top);

		List<Point> points = this.setting.points();
		if (points.size() == 2) {
			int x1 = screenX(points.get(0), left);
			int y1 = screenY(points.get(0), top);
			int x2 = screenX(points.get(1), left);
			int y2 = screenY(points.get(1), top);
			int minX = Math.min(x1, x2);
			int maxX = Math.max(x1, x2);
			int minY = Math.min(y1, y2);
			int maxY = Math.max(y1, y2);
			graphics.fill(minX, minY, maxX + 1, maxY + 1, Theme.withAlpha(palette.accent(), 0x50));
			graphics.renderOutline(minX, minY, maxX - minX + 1, maxY - minY + 1, palette.accent());
		}
		for (Point point : points) {
			int px = screenX(point, left);
			int py = screenY(point, top);
			graphics.fill(px - 2, py - 2, px + 3, py + 3, palette.crust());
			graphics.fill(px - 1, py - 1, px + 2, py + 2, palette.accent());
		}
	}

	private static void drawSilhouette(GuiGraphics graphics, Palette palette, int left, int top) {
		part(graphics, left, top, 4, 0, 8, 8, palette.overlay0());
		part(graphics, left, top, 4, 8, 8, 12, palette.surface2());
		part(graphics, left, top, 0, 8, 4, 12, palette.surface1());
		part(graphics, left, top, 12, 8, 4, 12, palette.surface1());
		part(graphics, left, top, 4, 20, 4, 12, palette.surface1());
		part(graphics, left, top, 8, 20, 4, 12, palette.surface0());
	}

	private static void part(GuiGraphics graphics, int left, int top, int u, int v, int width, int height, int color) {
		int x = left + u * SCALE;
		int y = top + v * SCALE;
		graphics.fill(x, y, x + width * SCALE, y + height * SCALE, color);
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		int left = modelLeft(x, width);
		int top = modelTop(y);
		boolean overModel = mouseX >= left - GRAB_RADIUS && mouseX <= left + MODEL_WIDTH + GRAB_RADIUS
				&& mouseY >= top - GRAB_RADIUS && mouseY <= top + MODEL_HEIGHT + GRAB_RADIUS;
		if (button != 0 || !overModel) {
			return isOver(x, y, width, height(), mouseX, mouseY);
		}
		List<Point> points = this.setting.points();
		for (int i = 0; i < points.size(); i++) {
			if (Math.abs(mouseX - screenX(points.get(i), left)) <= GRAB_RADIUS && Math.abs(mouseY - screenY(points.get(i), top)) <= GRAB_RADIUS) {
				this.dragIndex = i;
				this.moved = false;
				this.pressX = mouseX;
				this.pressY = mouseY;
				return true;
			}
		}
		this.setting.add(toPoint(mouseX, mouseY, left, top));
		return true;
	}

	@Override
	public void mouseReleased() {
		if (this.dragIndex >= 0 && !this.moved && this.dragIndex < this.setting.points().size()) {
			this.setting.remove(this.dragIndex);
		}
		this.dragIndex = -1;
	}

	private static int modelLeft(int x, int width) {
		return x + (width - MODEL_WIDTH) / 2;
	}

	private static int modelTop(int y) {
		return y + HEIGHT + PADDING;
	}

	private static Point toPoint(double mouseX, double mouseY, int left, int top) {
		return new Point((mouseX - left) / MODEL_WIDTH * 2.0 - 1.0, 1.0 - (mouseY - top) / MODEL_HEIGHT);
	}

	private static int screenX(Point point, int left) {
		return left + (int) Math.round((point.u() + 1.0) / 2.0 * MODEL_WIDTH);
	}

	private static int screenY(Point point, int top) {
		return top + (int) Math.round((1.0 - point.v()) * MODEL_HEIGHT);
	}
}
