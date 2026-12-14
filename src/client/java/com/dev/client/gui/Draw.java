package com.dev.client.gui;

import com.dev.Frayd;
import com.dev.client.hud.HudSettings;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;

import java.util.HashMap;
import java.util.Map;

public final class Draw {
	public static final int CHEVRON_SIZE = 5;
	public static final float RADIUS = 3.0F;
	private static final float STROKE = 0.6F;
	private static final float DOT_STROKE = 1.1F;
	private static final float MIN_STROKE_PIXELS = 1.3F;

	private static final Glyph CHEVRON_RIGHT = new Glyph("chevron_right", 3, 5, STROKE, 0.5F, 0.5F, 2.5F, 2.5F, 2.5F, 2.5F, 0.5F, 4.5F);
	private static final Glyph CHEVRON_LEFT = new Glyph("chevron_left", 3, 5, STROKE, 2.5F, 0.5F, 0.5F, 2.5F, 0.5F, 2.5F, 2.5F, 4.5F);
	private static final Glyph CHEVRON_UP = new Glyph("chevron_up", 5, 3, STROKE, 0.5F, 2.5F, 2.5F, 0.5F, 2.5F, 0.5F, 4.5F, 2.5F);
	private static final Glyph CHEVRON_DOWN = new Glyph("chevron_down", 5, 3, STROKE, 0.5F, 0.5F, 2.5F, 2.5F, 2.5F, 2.5F, 4.5F, 0.5F);
	private static final Glyph MENU_DOTS = new Glyph("menu_dots", 3, 5, DOT_STROKE, 1.5F, 0.5F, 1.5F, 0.5F, 1.5F, 2.5F, 1.5F, 2.5F, 1.5F, 4.5F, 1.5F, 4.5F);
	private static final Glyph CROSS = new Glyph("cross", 5, 5, STROKE, 0.5F, 0.5F, 4.5F, 4.5F, 4.5F, 0.5F, 0.5F, 4.5F);
	private static final Glyph RESET_ARROW = new Glyph("reset_arrow", 6, 6, STROKE, resetArrowSegments());

	private static final Identifier JIMMY = Frayd.id("textures/gui/jimmy.png");
	private static final Map<String, Identifier> TEXTURES = new HashMap<>();

	private Draw() {
	}

	public static void roundedRect(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		roundedRect(graphics, x, y, width, height, RADIUS, color);
	}

	public static void roundedRect(GuiGraphics graphics, float x, float y, float width, float height, float radius, int color) {
		float scale = pixelsPerUnit(graphics);
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / scale, 1.0F / scale);
		fillRounded(graphics, Math.round(x * scale), Math.round(y * scale), Math.round((x + width) * scale),
				Math.round((y + height) * scale), Math.round(radius * scale), color);
		graphics.pose().popMatrix();
	}

	public static void roundedTop(GuiGraphics graphics, int x, int y, int width, int height, int color) {
		float scale = pixelsPerUnit(graphics);
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / scale, 1.0F / scale);
		int left = Math.round(x * scale);
		int top = Math.round(y * scale);
		int right = Math.round((x + width) * scale);
		int bottom = Math.round((y + height) * scale);
		if (HudSettings.isJimmy()) {
			jimmy(graphics, left, top, right, bottom, color);
		} else {
			fillRoundedTop(graphics, left, top, right, bottom, Math.round(RADIUS * scale), color);
		}
		graphics.pose().popMatrix();
	}

	public static void fill(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
		if (HudSettings.isJimmy()) {
			jimmy(graphics, left, top, right, bottom, color);
		} else {
			graphics.fill(left, top, right, bottom, color);
		}
	}

	private static void jimmy(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
		int width = right - left;
		int height = bottom - top;
		if (width <= 0 || height <= 0) {
			return;
		}
		graphics.blit(RenderPipelines.GUI_TEXTURED, JIMMY, left, top, 0.0F, 0.0F, width, height, width, height, color | 0xFFFFFF);
	}

	public static void framedBox(GuiGraphics graphics, int x, int y, int width, int height, int fill, int border) {
		float scale = pixelsPerUnit(graphics);
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / scale, 1.0F / scale);
		int left = Math.round(x * scale);
		int top = Math.round(y * scale);
		int right = Math.round((x + width) * scale);
		int bottom = Math.round((y + height) * scale);
		fill(graphics, left, top, right, top + 1, border);
		fill(graphics, left, bottom - 1, right, bottom, border);
		fill(graphics, left, top + 1, left + 1, bottom - 1, border);
		fill(graphics, right - 1, top + 1, right, bottom - 1, border);
		fill(graphics, left + 1, top + 1, right - 1, bottom - 1, fill);
		graphics.pose().popMatrix();
	}

	public static void roundedPanel(GuiGraphics graphics, int x, int y, int width, int height, int fill, int border) {
		float scale = pixelsPerUnit(graphics);
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / scale, 1.0F / scale);
		int left = Math.round(x * scale);
		int top = Math.round(y * scale);
		int right = Math.round((x + width) * scale);
		int bottom = Math.round((y + height) * scale);
		int radius = Math.round(RADIUS * scale);
		if (HudSettings.isJimmy()) {
			jimmy(graphics, left, top, right, bottom, fill);
		} else {
			if (fill >>> 24 == 0xFF) {
				fillRounded(graphics, left, top, right, bottom, radius, border);
			} else {
				strokeRounded(graphics, left, top, right, bottom, radius, border);
			}
			fillRounded(graphics, left + 1, top + 1, right - 1, bottom - 1, Math.max(0, radius - 1), fill);
		}
		graphics.pose().popMatrix();
	}

	public static void chevronRight(GuiGraphics graphics, int x, int y, int color) {
		glyph(graphics, CHEVRON_RIGHT, x, y, color);
	}

	public static void chevronLeft(GuiGraphics graphics, int x, int y, int color) {
		glyph(graphics, CHEVRON_LEFT, x, y, color);
	}

	public static void chevronVertical(GuiGraphics graphics, int x, int y, boolean up, int color) {
		glyph(graphics, up ? CHEVRON_UP : CHEVRON_DOWN, x, y, color);
	}

	public static void menuDots(GuiGraphics graphics, int x, int y, int color) {
		glyph(graphics, MENU_DOTS, x - 1, y, color);
	}

	public static void cross(GuiGraphics graphics, int x, int y, int color) {
		glyph(graphics, CROSS, x, y, color);
	}

	public static void resetArrow(GuiGraphics graphics, float centerX, float centerY, float size, int color) {
		float pixels = pixelsPerUnit(graphics);
		float left = Math.round((centerX - size / 2.0F) * pixels) / pixels;
		float top = Math.round((centerY - size / 2.0F) * pixels) / pixels;
		float scale = size / RESET_ARROW.width();
		graphics.pose().pushMatrix();
		graphics.pose().translate(left, top);
		graphics.pose().scale(scale, scale);
		glyph(graphics, RESET_ARROW, 0, 0, color);
		graphics.pose().popMatrix();
	}

	private static float[] resetArrowSegments() {
		int steps = 16;
		float center = 3.0F;
		float radius = 2.3F;
		double start = Math.toRadians(-60.0);
		double sweep = Math.toRadians(-280.0);
		float[] segments = new float[steps * 4 + 8];
		float lastX = center + radius * (float) Math.cos(start);
		float lastY = center + radius * (float) Math.sin(start);
		for (int i = 1; i <= steps; i++) {
			double angle = start + sweep * i / steps;
			float x = center + radius * (float) Math.cos(angle);
			float y = center + radius * (float) Math.sin(angle);
			segments[(i - 1) * 4] = lastX;
			segments[(i - 1) * 4 + 1] = lastY;
			segments[(i - 1) * 4 + 2] = x;
			segments[(i - 1) * 4 + 3] = y;
			lastX = x;
			lastY = y;
		}
		double end = start + sweep;
		float directionX = (float) Math.sin(end);
		float directionY = (float) -Math.cos(end);
		float normalX = -directionY;
		float normalY = directionX;
		int head = steps * 4;
		segments[head] = lastX;
		segments[head + 1] = lastY;
		segments[head + 2] = lastX - directionX * 1.3F + normalX;
		segments[head + 3] = lastY - directionY * 1.3F + normalY;
		segments[head + 4] = lastX;
		segments[head + 5] = lastY;
		segments[head + 6] = lastX - directionX * 1.3F - normalX;
		segments[head + 7] = lastY - directionY * 1.3F - normalY;
		return segments;
	}

	private static float pixelsPerUnit(GuiGraphics graphics) {
		Matrix3x2f pose = graphics.pose();
		float poseScale = (float) Math.sqrt(pose.m00 * pose.m00 + pose.m01 * pose.m01);
		return poseScale * Minecraft.getInstance().getWindow().getGuiScale();
	}

	private static void fillRounded(GuiGraphics graphics, int left, int top, int right, int bottom, int radius, int color) {
		if (right <= left || bottom <= top) {
			return;
		}
		if (HudSettings.isJimmy()) {
			jimmy(graphics, left, top, right, bottom, color);
			return;
		}
		radius = Math.min(radius, Math.min(right - left, bottom - top) / 2);
		if (radius <= 0) {
			graphics.fill(left, top, right, bottom, color);
			return;
		}
		int r = radius;
		int size = r * 2;
		Identifier disc = disc(r);
		graphics.blit(RenderPipelines.GUI_TEXTURED, disc, left, top, 0, 0, r, r, size, size, color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, disc, right - r, top, r, 0, r, r, size, size, color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, disc, left, bottom - r, 0, r, r, r, size, size, color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, disc, right - r, bottom - r, r, r, r, r, size, size, color);
		graphics.fill(left + r, top, right - r, bottom, color);
		graphics.fill(left, top + r, left + r, bottom - r, color);
		graphics.fill(right - r, top + r, right, bottom - r, color);
	}

	private static void fillRoundedTop(GuiGraphics graphics, int left, int top, int right, int bottom, int radius, int color) {
		if (right <= left || bottom <= top) {
			return;
		}
		int r = Math.min(radius, Math.min((right - left) / 2, bottom - top));
		if (r <= 0) {
			graphics.fill(left, top, right, bottom, color);
			return;
		}
		int size = r * 2;
		Identifier disc = disc(r);
		graphics.blit(RenderPipelines.GUI_TEXTURED, disc, left, top, 0, 0, r, r, size, size, color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, disc, right - r, top, r, 0, r, r, size, size, color);
		graphics.fill(left + r, top, right - r, bottom, color);
		graphics.fill(left, top + r, left + r, bottom, color);
		graphics.fill(right - r, top + r, right, bottom, color);
	}

	private static void strokeRounded(GuiGraphics graphics, int left, int top, int right, int bottom, int radius, int color) {
		if (right <= left || bottom <= top) {
			return;
		}
		int r = Math.min(radius, Math.min(right - left, bottom - top) / 2);
		if (r <= 0) {
			graphics.fill(left, top, right, top + 1, color);
			graphics.fill(left, bottom - 1, right, bottom, color);
			graphics.fill(left, top + 1, left + 1, bottom - 1, color);
			graphics.fill(right - 1, top + 1, right, bottom - 1, color);
			return;
		}
		int size = r * 2;
		Identifier ring = texture("ring_" + r, size, size, (px, py) -> {
			float distance = (float) Math.sqrt((px - r) * (px - r) + (py - r) * (py - r));
			return Mth.clamp(r - distance + 0.5F, 0.0F, 1.0F) - Mth.clamp(r - 1 - distance + 0.5F, 0.0F, 1.0F);
		});
		graphics.blit(RenderPipelines.GUI_TEXTURED, ring, left, top, 0, 0, r, r, size, size, color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, ring, right - r, top, r, 0, r, r, size, size, color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, ring, left, bottom - r, 0, r, r, r, size, size, color);
		graphics.blit(RenderPipelines.GUI_TEXTURED, ring, right - r, bottom - r, r, r, r, r, size, size, color);
		graphics.fill(left + r, top, right - r, top + 1, color);
		graphics.fill(left + r, bottom - 1, right - r, bottom, color);
		graphics.fill(left, top + r, left + 1, bottom - r, color);
		graphics.fill(right - 1, top + r, right, bottom - r, color);
	}

	private static Identifier disc(int r) {
		int size = r * 2;
		return texture("disc_" + r, size, size, (px, py) -> Mth.clamp(r - (float) Math.sqrt((px - r) * (px - r) + (py - r) * (py - r)) + 0.5F, 0.0F, 1.0F));
	}

	private static void glyph(GuiGraphics graphics, Glyph glyph, int x, int y, int color) {
		float scale = pixelsPerUnit(graphics);
		float halfStroke = Math.max(glyph.stroke() * scale, MIN_STROKE_PIXELS) / 2.0F;
		int pad = Mth.ceil(halfStroke) + 1;
		int width = Mth.ceil(glyph.width() * scale) + pad * 2;
		int height = Mth.ceil(glyph.height() * scale) + pad * 2;
		Identifier texture = texture(glyph.name() + "_" + Math.round(scale * 100.0F), width, height, (px, py) -> {
			float unitX = (px - pad) / scale;
			float unitY = (py - pad) / scale;
			float nearest = Float.MAX_VALUE;
			float[] s = glyph.segments();
			for (int i = 0; i + 3 < s.length; i += 4) {
				nearest = Math.min(nearest, segmentDistance(unitX, unitY, s[i], s[i + 1], s[i + 2], s[i + 3]));
			}
			return Mth.clamp(halfStroke + 0.5F - nearest * scale, 0.0F, 1.0F);
		});
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / scale, 1.0F / scale);
		graphics.blit(RenderPipelines.GUI_TEXTURED, texture, Math.round(x * scale) - pad, Math.round(y * scale) - pad, 0, 0,
				width, height, width, height, color);
		graphics.pose().popMatrix();
	}

	private static Identifier texture(String name, int width, int height, Coverage coverage) {
		return TEXTURES.computeIfAbsent(name, key -> {
			NativeImage image = new NativeImage(width, height, false);
			for (int py = 0; py < height; py++) {
				for (int px = 0; px < width; px++) {
					int alpha = Math.round(coverage.at(px + 0.5F, py + 0.5F) * 255.0F);
					image.setPixel(px, py, (alpha << 24) | 0xFFFFFF);
				}
			}
			Identifier id = Frayd.id("generated/ui/" + key);
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Frayd UI " + key, image));
			return id;
		});
	}

	private static float segmentDistance(float px, float py, float ax, float ay, float bx, float by) {
		float abx = bx - ax;
		float aby = by - ay;
		float lengthSqr = abx * abx + aby * aby;
		float t = lengthSqr == 0.0F ? 0.0F : Mth.clamp(((px - ax) * abx + (py - ay) * aby) / lengthSqr, 0.0F, 1.0F);
		float dx = px - (ax + abx * t);
		float dy = py - (ay + aby * t);
		return (float) Math.sqrt(dx * dx + dy * dy);
	}

	@FunctionalInterface
	private interface Coverage {
		float at(float px, float py);
	}

	private record Glyph(String name, int width, int height, float stroke, float... segments) {
	}
}
