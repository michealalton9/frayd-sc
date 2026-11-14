package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;

import java.util.List;

public class NetherCoordsHud extends HudComponent {
	public NetherCoordsHud() {
		super("nether_coords", HudSettings.NETHER_COORDS_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			return List.of();
		}
		if (mc.level.dimension() == Level.OVERWORLD) {
			return List.of(new Line("Nether", format(player.getX() / 8.0, player.getY(), player.getZ() / 8.0)));
		}
		if (mc.level.dimension() == Level.NETHER) {
			return List.of(new Line("Overworld", format(player.getX() * 8.0, player.getY(), player.getZ() * 8.0)));
		}
		return List.of(new Line("Nether", "N/A"));
	}

	private static String format(double x, double y, double z) {
		return String.format("%.1f, %.1f, %.1f", x, y, z);
	}
}
