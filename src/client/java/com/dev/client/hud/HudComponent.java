package com.dev.client.hud;

import com.dev.client.setting.BooleanSetting;
import com.dev.client.text.TextRenderer;

import java.util.List;

public abstract class HudComponent {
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

	public Placement initialPlacement() {
		return Placement.RANDOM;
	}

	public String getId() {
		return this.id;
	}

	public String getName() {
		return this.toggle.getName();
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
			return this.value.isEmpty() ? this.label : this.label + " " + this.value;
		}
	}
}
