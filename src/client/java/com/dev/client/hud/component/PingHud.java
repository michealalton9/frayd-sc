package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.hud.PingTracker;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.List;

public class PingHud extends HudComponent {
	public PingHud() {
		super("ping", HudSettings.PING_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener connection = mc.getConnection();
		PlayerInfo info = connection == null || mc.player == null ? null : connection.getPlayerInfo(mc.player.getUUID());
		int ping = connection == null ? -1 : PingTracker.latency(info == null ? -1 : info.getLatency());
		return List.of(new Line("Ping", ping < 0 ? "--" : ping + "ms"));
	}

	@Override
	public Placement initialPlacement() {
		return Placement.TOP_LEFT;
	}
}
