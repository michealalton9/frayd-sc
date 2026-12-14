package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.GamemodeAlert;
import com.dev.client.text.TextRenderer;

import java.util.List;

public class SpectatorListHud extends HudComponent {
	public SpectatorListHud() {
		super("spectator_list", HudSettings.SPECTATOR_LIST_HUD);
	}

	@Override
	public boolean isEnabled() {
		return super.isEnabled() && ModuleManager.get(GamemodeAlert.class).isEnabled();
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		return ModuleManager.get(GamemodeAlert.class).hudLines();
	}
}
