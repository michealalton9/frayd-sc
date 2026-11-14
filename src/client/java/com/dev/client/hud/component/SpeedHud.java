package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.List;

public class SpeedHud extends HudComponent {
	public SpeedHud() {
		super("speed", HudSettings.SPEED_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		LocalPlayer player = Minecraft.getInstance().player;
		double speed = 0.0;
		if (player != null) {
			double dx = player.getX() - player.xo;
			double dz = player.getZ() - player.zo;
			speed = Math.sqrt(dx * dx + dz * dz) * 20.0;
		}
		return List.of(new Line("Speed", String.format("%.2f b/s", speed)));
	}
}
