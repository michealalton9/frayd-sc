package com.dev.client.module.overheat;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;

final class SpeedMeter {
	private static final float CENTER_X_FRAC = 0.5F;
	private static final float CENTER_Y_FRAC = 0.035F;
	private static final float RADIUS_FRAC = 0.0827F;
	private static final float MAX_BPS = 32.0F;
	private static final int FADE_START_TICK = 13;
	private static final float RING_INNER = 0.90F;
	private static final float RING_OUTER = 1.00F;
	private static final float TICK_INNER = 0.74F;
	private static final float TICK_OUTER = 0.87F;
	private static final float TICK_HALF_WIDTH = 0.016F;
	private static final int TICK_COUNT = 17;
	private static final float BACKING_RADIUS = 1.00F;
	private static final float TEXT_HEIGHT = 0.30F;
	private static final float TEXT_Y = 0.36F;
	private static final float SEG_DEGREES = 2.0F;
	private static final float SMOOTH_TAU = 0.06F;
	private static final int COLOR_ARC = 0xFF427DF5;
	private static final int COLOR_ARC_OVER = 0xFF910D0F;
	private static final int COLOR_TICK = 0x99FFFFFF;
	private static final int COLOR_BACKING = 0x4D000000;

	private float shownBps;
	private long lastNanos;

	void render(GuiGraphics graphics, LocalPlayer player, OverheatFx fx, float fade) {
		Vec3 v = player.getDeltaMovement();
		float target = (float) (Math.sqrt(v.x * v.x + v.z * v.z) * 20.0);
		long now = System.nanoTime();
		float dt = this.lastNanos == 0L ? 0.016F : Math.min(0.1F, (now - this.lastNanos) / 1.0e9F);
		this.lastNanos = now;
		this.shownBps += (target - this.shownBps) * (1.0F - (float) Math.exp(-dt / SMOOTH_TAU));

		float r = graphics.guiHeight() * RADIUS_FRAC;
		float cx = graphics.guiWidth() * CENTER_X_FRAC + fx.hudSwayX();
		float cy = graphics.guiHeight() * CENTER_Y_FRAC + fx.hudSwayY();
		float fill = Mth.clamp(this.shownBps / MAX_BPS, 0.0F, 1.0F);
		float fadeStart = MAX_BPS * FADE_START_TICK / (TICK_COUNT - 1);
		float over = Mth.clamp((this.shownBps - fadeStart) / (MAX_BPS - fadeStart), 0.0F, 1.0F);
		int arcColor = faded(lerpColor(COLOR_ARC, COLOR_ARC_OVER, over), fade);

		FloatArrayList points = new FloatArrayList();
		IntArrayList colors = new IntArrayList();
		ring(points, colors, cx, cy, 0.0F, r * BACKING_RADIUS, 0.0F, 180.0F, faded(COLOR_BACKING, fade));
		for (int i = 0; i < TICK_COUNT; i++) {
			tick(points, colors, cx, cy, r * TICK_INNER, r * TICK_OUTER, 180.0F - 180.0F * i / (TICK_COUNT - 1), faded(COLOR_TICK, fade));
		}
		if (fill > 0.0F) {
			ring(points, colors, cx, cy, r * RING_INNER, r * RING_OUTER, 180.0F - 180.0F * fill, 180.0F, arcColor);
		}
		Matrix3x2f pose = new Matrix3x2f(graphics.pose());
		int left = Mth.floor(cx - r);
		int top = Mth.floor(cy - r);
		int size = Mth.ceil(r * 2.0F) + 1;
		ScreenRectangle bounds = new ScreenRectangle(left, top, size, size).transformMaxBounds(pose);
		graphics.guiRenderState.submitGuiElement(new QuadsRenderState(pose, points.toFloatArray(), colors.toIntArray(), bounds));

		Font font = Minecraft.getInstance().font;
		String text = Integer.toString(Math.round(this.shownBps));
		float scale = TEXT_HEIGHT * r / 7.0F;
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy + r * TEXT_Y);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(-font.width(text) / 2.0F, -4.5F);
		graphics.drawString(font, text, 0, 0, arcColor, false);
		graphics.pose().popMatrix();
	}

	private static void ring(FloatArrayList points, IntArrayList colors, float cx, float cy, float rIn, float rOut, float aLo, float aHi, int color) {
		int segs = Math.max(1, Math.round((aHi - aLo) / SEG_DEGREES));
		for (int i = 0; i < segs; i++) {
			float t0 = aLo + (aHi - aLo) * i / segs;
			float t1 = aLo + (aHi - aLo) * (i + 1) / segs;
			point(points, cx, cy, t1, rIn);
			point(points, cx, cy, t1, rOut);
			point(points, cx, cy, t0, rOut);
			point(points, cx, cy, t0, rIn);
			colors.add(color);
		}
	}

	private static void tick(FloatArrayList points, IntArrayList colors, float cx, float cy, float rIn, float rOut, float deg, int color) {
		float a = deg * Mth.DEG_TO_RAD;
		float ux = Mth.cos(a);
		float uy = Mth.sin(a);
		float tx = -uy * TICK_HALF_WIDTH * rOut;
		float ty = ux * TICK_HALF_WIDTH * rOut;
		points.add(cx + ux * rIn + tx);
		points.add(cy + uy * rIn + ty);
		points.add(cx + ux * rOut + tx);
		points.add(cy + uy * rOut + ty);
		points.add(cx + ux * rOut - tx);
		points.add(cy + uy * rOut - ty);
		points.add(cx + ux * rIn - tx);
		points.add(cy + uy * rIn - ty);
		colors.add(color);
	}

	private static void point(FloatArrayList points, float cx, float cy, float deg, float radius) {
		float a = deg * Mth.DEG_TO_RAD;
		points.add(cx + Mth.cos(a) * radius);
		points.add(cy + Mth.sin(a) * radius);
	}

	private static int faded(int color, float fade) {
		return Math.round(((color >>> 24) & 0xFF) * fade) << 24 | color & 0xFFFFFF;
	}

	private static int lerpColor(int a, int b, float t) {
		int alpha = Math.round(((a >>> 24) & 0xFF) + (((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * t);
		int red = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int green = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int blue = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return alpha << 24 | red << 16 | green << 8 | blue;
	}
}
