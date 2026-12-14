package com.dev.client.module.render;

import com.dev.client.module.overheat.QuadsRenderState;
import com.dev.client.text.TextRenderer;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.List;

final class DirectionArcs {
	private static final float LENGTH = 26.0F;
	private static final float MAX_SPAN = 120.0F * Mth.DEG_TO_RAD;
	private static final float THICKNESS = 2.0F;
	private static final float GLOW = 2.5F;
	private static final int GLOW_ALPHA = 0x48;
	private static final int SEGMENTS = 20;
	private static final float TURN_RATE = 10.0F;
	private static final float LABEL_SCALE = 0.7F;
	private static final float LABEL_GAP = 3.0F;

	private final FloatArrayList glowPoints = new FloatArrayList();
	private final IntArrayList glowColors = new IntArrayList();
	private final FloatArrayList corePoints = new FloatArrayList();
	private final IntArrayList coreColors = new IntArrayList();
	private final List<Label> labels = new ArrayList<>();
	private GuiGraphics graphics;
	private float centerX;
	private float centerY;
	private float radius;
	private float scale;
	private float easing;
	private long lastNanos;

	void begin(GuiGraphics graphics, float radius, float scale) {
		this.graphics = graphics;
		this.centerX = graphics.guiWidth() / 2.0F;
		this.centerY = graphics.guiHeight() / 2.0F;
		this.radius = radius;
		this.scale = scale;
		long now = System.nanoTime();
		float delta = this.lastNanos == 0L ? 0.0F : Math.min(0.25F, (now - this.lastNanos) / 1.0e9F);
		this.lastNanos = now;
		this.easing = 1.0F - (float) Math.exp(-TURN_RATE * delta);
		this.glowPoints.clear();
		this.glowColors.clear();
		this.corePoints.clear();
		this.coreColors.clear();
		this.labels.clear();
	}

	float easing() {
		return this.easing;
	}

	void draw(float angleDegrees, int rgb, float alpha, String label) {
		float thickness = THICKNESS * this.scale;
		float glow = thickness + GLOW * 2.0F * this.scale;
		float span = Math.min(MAX_SPAN, LENGTH * this.scale / this.radius);
		float middle = angleDegrees * Mth.DEG_TO_RAD;
		for (int i = 0; i < SEGMENTS; i++) {
			float from = middle - span / 2.0F + span * i / SEGMENTS;
			float to = middle - span / 2.0F + span * (i + 1) / SEGMENTS;
			float fade = (float) Math.pow(Mth.sin((i + 0.5F) / SEGMENTS * Mth.PI), 0.6);
			quad(this.glowPoints, this.glowColors, from, to, this.radius - glow / 2.0F, this.radius + glow / 2.0F,
					Math.round(GLOW_ALPHA * fade * alpha) << 24 | rgb & 0xFFFFFF);
			quad(this.corePoints, this.coreColors, from, to, this.radius - thickness / 2.0F, this.radius + thickness / 2.0F,
					Math.round(255 * fade * alpha) << 24 | rgb & 0xFFFFFF);
		}
		if (label != null) {
			float distance = this.radius + glow / 2.0F + LABEL_GAP * this.scale;
			this.labels.add(new Label(label, this.centerX + Mth.sin(middle) * distance, this.centerY - Mth.cos(middle) * distance,
					Mth.sin(middle), -Mth.cos(middle), Math.round(255 * alpha) << 24 | rgb & 0xFFFFFF));
		}
	}

	void end() {
		if (this.graphics == null) {
			return;
		}
		FloatArrayList points = new FloatArrayList(this.glowPoints);
		points.addAll(this.corePoints);
		IntArrayList colors = new IntArrayList(this.glowColors);
		colors.addAll(this.coreColors);
		if (!colors.isEmpty()) {
			Matrix3x2f pose = new Matrix3x2f(this.graphics.pose());
			ScreenRectangle bounds = new ScreenRectangle(0, 0, this.graphics.guiWidth(), this.graphics.guiHeight()).transformMaxBounds(pose);
			this.graphics.guiRenderState.submitGuiElement(new QuadsRenderState(pose, points.toFloatArray(), colors.toIntArray(), bounds));
		}
		TextRenderer text = TextRenderer.hud().scaled(LABEL_SCALE * this.scale);
		for (Label label : this.labels) {
			int width = text.width(label.text());
			int height = text.lineHeight();
			float x = label.x() - width / 2.0F + label.outX() * width / 2.0F;
			float y = label.y() - height / 2.0F + label.outY() * height / 2.0F;
			text.draw(this.graphics, label.text(), Math.round(x), Math.round(y), label.color(), true);
		}
		this.graphics = null;
	}

	private void quad(FloatArrayList points, IntArrayList colors, float from, float to, float inner, float outer, int color) {
		point(points, to, inner);
		point(points, to, outer);
		point(points, from, outer);
		point(points, from, inner);
		colors.add(color);
	}

	private void point(FloatArrayList points, float angle, float distance) {
		points.add(this.centerX + Mth.sin(angle) * distance);
		points.add(this.centerY - Mth.cos(angle) * distance);
	}

	private record Label(String text, float x, float y, float outX, float outY, int color) {
	}
}
