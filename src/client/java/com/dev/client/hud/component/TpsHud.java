package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.hud.TpsTracker;
import com.dev.client.text.TextRenderer;

import java.util.List;
import java.util.OptionalDouble;

public class TpsHud extends HudComponent {
	public TpsHud() {
		super("tps", HudSettings.TPS_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		OptionalDouble tps = TpsTracker.tps();
		return List.of(new Line("TPS", tps.isPresent() ? String.format("%.1f", tps.getAsDouble()) : "--"));
	}

	@Override
	public Placement initialPlacement() {
		return Placement.TOP_LEFT;
	}
}
