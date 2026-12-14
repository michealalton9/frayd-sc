package com.dev.client.module.render;

import com.dev.client.hud.HudComponent;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class GamemodeAlert extends Module {
	private final BooleanSetting chatAlerts = register(new BooleanSetting("Chat Alerts", true));
	private final BooleanSetting switchAlert = register(new BooleanSetting("Gamemode Switch Alert", false));
	private final BooleanSetting highlight = register(new BooleanSetting("Highlight", true));
	private final ColorSetting color = register(new ColorSetting("Color", 0xFFFF55FF));

	private final Map<UUID, String> spectators = new LinkedHashMap<>();
	private final Map<UUID, GameType> modes = new HashMap<>();
	private ClientPacketListener connection;

	public GamemodeAlert() {
		super("GamemodeAlert", Category.RENDER, "Tells you when a player in the tab list goes into or out of spectator mode, or with Gamemode Switch Alert, changes to any game mode.");
		this.color.visibleWhen(this.highlight::get);
	}

	@Override
	protected void onDisable() {
		this.spectators.clear();
		this.modes.clear();
		this.connection = null;
	}

	public void tick(Minecraft mc) {
		if (!isEnabled() || mc.player == null || mc.getConnection() == null) {
			return;
		}
		boolean fresh = mc.getConnection() != this.connection;
		if (fresh) {
			this.spectators.clear();
			this.modes.clear();
			this.connection = mc.getConnection();
		}
		Map<UUID, String> current = new HashMap<>();
		Map<UUID, String> everyone = new HashMap<>();
		Map<UUID, GameType> nowModes = new HashMap<>();
		for (PlayerInfo info : this.connection.getOnlinePlayers()) {
			GameProfile profile = info.getProfile();
			if (profile.id().equals(mc.player.getUUID())) {
				continue;
			}
			everyone.put(profile.id(), profile.name());
			GameType mode = info.getGameMode();
			if (mode != null) {
				nowModes.put(profile.id(), mode);
				GameType before = this.modes.get(profile.id());
				if (this.switchAlert.get() && before != null && before != mode && mode != GameType.SPECTATOR && before != GameType.SPECTATOR) {
					alert(profile.name() + " switched from " + label(before) + " to " + label(mode) + " mode.");
				}
			}
			if (mode == GameType.SPECTATOR) {
				current.put(profile.id(), profile.name());
			}
		}
		for (Map.Entry<UUID, String> entry : current.entrySet()) {
			if (!this.spectators.containsKey(entry.getKey())) {
				alert(entry.getValue() + " is in spectator mode.");
			}
		}
		for (Map.Entry<UUID, String> entry : this.spectators.entrySet()) {
			if (!current.containsKey(entry.getKey()) && everyone.containsKey(entry.getKey())) {
				alert(entry.getValue() + " left spectator mode.");
			}
		}
		this.spectators.clear();
		this.spectators.putAll(current);
		this.modes.clear();
		this.modes.putAll(nowModes);
	}

	private static String label(GameType mode) {
		String name = mode.getName();
		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}

	private void alert(String text) {
		if (this.chatAlerts.get()) {
			ToggleNotifications.info("GamemodeAlert: " + text);
		}
	}

	public List<HudComponent.Line> hudLines() {
		if (!isEnabled() || this.spectators.isEmpty()) {
			return List.of();
		}
		List<HudComponent.Line> lines = new ArrayList<>();
		for (String name : this.spectators.values()) {
			lines.add(new HudComponent.Line(name, "spectator"));
		}
		return lines;
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || !this.highlight.get() || mc.level == null || this.spectators.isEmpty()) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		for (UUID uuid : this.spectators.keySet()) {
			Player player = mc.level.getPlayerByUUID(uuid);
			if (player == null || player == mc.player) {
				continue;
			}
			Vec3 offset = player.getPosition(partial).subtract(player.position());
			WorldLines.box(lines, pose, camera, player.getBoundingBox().move(offset), this.color.get());
		}
	}
}
