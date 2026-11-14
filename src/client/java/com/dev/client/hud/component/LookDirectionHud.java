package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

import java.util.List;

public class LookDirectionHud extends HudComponent {
	private static final String[] DIRECTIONS = {
			"South", "South West", "West", "North West", "North", "North East", "East", "South East"
	};

	public LookDirectionHud() {
		super("look_direction", HudSettings.LOOK_DIRECTION_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return List.of();
		}
		float yaw = Mth.wrapDegrees(player.getYRot());
		float pitch = player.getXRot();
		String direction = DIRECTIONS[Math.floorMod(Math.round(yaw / 45.0F), DIRECTIONS.length)];
		return List.of(new Line("Facing", String.format("%s (%.1f° / %.1f°)", direction, yaw, pitch)));
	}
}
