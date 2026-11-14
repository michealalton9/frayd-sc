package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;

import java.util.List;

public class FpsHud extends HudComponent {
	public FpsHud() {
		super("fps", HudSettings.FPS_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		return List.of(new Line("FPS", String.valueOf(Minecraft.getInstance().getFps())));
	}

	@Override
	public Placement initialPlacement() {
		return Placement.TOP_LEFT;
	}
}
