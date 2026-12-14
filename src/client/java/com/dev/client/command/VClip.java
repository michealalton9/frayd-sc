package com.dev.client.command;

import com.dev.client.FraydClient;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.render.Freecam;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.world.entity.Entity;

public final class VClip {
	private static final String DOT_COMMAND = ".vclip";

	private VClip() {
	}

	public static int run(double blocks) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return 0;
		}
		int packets = (int) Math.ceil(Math.abs(blocks / 10.0));
		if (packets > 20) {
			packets = 1;
		}
		Entity vehicle = player.getVehicle();
		if (player.isPassenger() && vehicle != null) {
			for (int i = 0; i < packets - 1; i++) {
				player.connection.send(ServerboundMoveVehiclePacket.fromEntity(vehicle));
			}
			vehicle.setPos(vehicle.getX(), vehicle.getY() + blocks, vehicle.getZ());
			player.connection.send(ServerboundMoveVehiclePacket.fromEntity(vehicle));
		} else {
			for (int i = 0; i < packets - 1; i++) {
				player.connection.send(new ServerboundMovePlayerPacket.StatusOnly(true, player.horizontalCollision));
			}
			player.connection.send(new ServerboundMovePlayerPacket.Pos(player.getX(), player.getY() + blocks, player.getZ(), true, player.horizontalCollision));
			player.setPos(player.getX(), player.getY() + blocks, player.getZ());
		}
		return 1;
	}

	public static void suggestFreecam(SuggestionsBuilder builder) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		Freecam freecam = ModuleManager.get(Freecam.class);
		if (!FraydClient.isRunning() || player == null || !freecam.isActive()) {
			return;
		}
		double cameraY = freecam.position(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).y;
		double offset = Math.round((cameraY - player.getEyeY()) * 10.0) / 10.0;
		if (Math.abs(offset) < 0.5) {
			return;
		}
		String text = offset == Math.rint(offset) ? Long.toString((long) offset) : Double.toString(offset);
		if (text.startsWith(builder.getRemaining())) {
			builder.suggest(text, Component.literal("Moves your eyes to Freecam's height (Y " + String.format(Locale.ROOT, "%.1f", cameraY) + ")"));
		}
	}

	public static boolean handleChat(String message) {
		String trimmed = message.trim();
		String lower = trimmed.toLowerCase(Locale.ROOT);
		if (!lower.equals(DOT_COMMAND) && !lower.startsWith(DOT_COMMAND + " ")) {
			return false;
		}
		String argument = trimmed.substring(DOT_COMMAND.length()).trim();
		try {
			run(Double.parseDouble(argument));
		} catch (NumberFormatException e) {
			ToggleNotifications.info("Usage: .vclip <blocks> (negative goes down)");
		}
		return true;
	}
}
