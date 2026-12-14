package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.Freecam;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class CurrentCoordsHud extends HudComponent {
	public CurrentCoordsHud() {
		super("current_coords", HudSettings.CURRENT_COORDS_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return List.of();
		}
		Freecam freecam = ModuleManager.get(Freecam.class);
		Vec3 position = freecam.isActive()
				? freecam.position(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false))
				: player.position();
		return List.of(new Line("Cords", String.format("%.1f, %.1f, %.1f", position.x, position.y, position.z)));
	}
}
