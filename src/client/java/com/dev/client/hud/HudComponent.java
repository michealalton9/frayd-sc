package com.dev.client.hud;

import com.dev.client.setting.BooleanSetting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

public abstract class HudComponent {
	public static final int LINE_SPACING = 1;
	private final String id;
	private final BooleanSetting toggle;
	private double fractionX;
	private double fractionY;
	private boolean placed;

	protected HudComponent(String id, BooleanSetting toggle) {
		this.id = id;
		this.toggle = toggle;
	}

	public abstract List<Line> lines(TextRenderer text);

	public int width(TextRenderer text, List<Line> lines) {
		return lines.stream().mapToInt(line -> text.width(line.full())).max().orElse(0);
	}

	public int height(TextRenderer text, List<Line> lines) {
		return lines.size() * (text.lineHeight() + LINE_SPACING) - LINE_SPACING;
	}

	public void draw(GuiGraphics graphics, TextRenderer text, List<Line> lines, int innerWidth, boolean alignRight, int color) {
		int lineY = 0;
		for (Line line : lines) {
			int lineX = alignRight ? innerWidth - text.width(line.full()) : 0;
			text.draw(graphics, Lang.get("HUD label", line.label()), lineX, lineY, color, true);
			if (!line.value().isEmpty()) {
				text.draw(graphics, " " + line.value(), lineX + text.width(Lang.get("HUD label", line.label())), lineY, color, true);
			}
			lineY += text.lineHeight() + LINE_SPACING;
		}
	}

	public Placement initialPlacement() {
		return Placement.RANDOM;
	}

	public String getId() {
		return this.id;
	}

	public String getName() {
		return this.toggle.displayName();
	}

	public boolean isEnabled() {
		return this.toggle.get();
	}

	public boolean isPlaced() {
		return this.placed;
	}

	public double getFractionX() {
		return this.fractionX;
	}

	public double getFractionY() {
		return this.fractionY;
	}

	public void setFractions(double fractionX, double fractionY) {
		this.fractionX = Math.clamp(fractionX, 0.0, 1.0);
		this.fractionY = Math.clamp(fractionY, 0.0, 1.0);
		this.placed = true;
	}

	public enum Placement {
		RANDOM,
		TOP_LEFT,
		TOP_RIGHT
	}

	public record Line(String label, String value) {
		public String full() {
			String shown = Lang.get("HUD label", this.label);
			return this.value.isEmpty() ? shown : shown + " " + this.value;
		}
	}
}
