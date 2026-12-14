package com.dev.client.command;

import com.dev.client.FraydClient;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.movement.Excavator;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class FraydCommands {
	private FraydCommands() {
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommandManager.literal("Search-Web")
				.executes(context -> searchWeb(""))
				.then(ClientCommandManager.argument("query", StringArgumentType.greedyString())
						.executes(context -> searchWeb(StringArgumentType.getString(context, "query")))));
		dispatcher.register(ClientCommandManager.literal("vclip")
				.then(ClientCommandManager.argument("blocks", DoubleArgumentType.doubleArg())
						.suggests((context, builder) -> {
							VClip.suggestFreecam(builder);
							return builder.buildFuture();
						})
						.executes(context -> vclip(DoubleArgumentType.getDouble(context, "blocks")))));
		dispatcher.register(ClientCommandManager.literal("excavate")
				.executes(context -> excavate("help"))
				.then(ClientCommandManager.literal("pos1").executes(context -> excavate("pos1")))
				.then(ClientCommandManager.literal("pos2").executes(context -> excavate("pos2")))
				.then(ClientCommandManager.literal("start").executes(context -> excavate("start")))
				.then(ClientCommandManager.literal("stop").executes(context -> excavate("stop")))
				.then(ClientCommandManager.literal("clear").executes(context -> excavate("clear"))));
		dispatcher.register(ClientCommandManager.literal("copycords").executes(context -> copyCords()));
	}

	private static int copyCords() {
		if (!FraydClient.isRunning()) {
			return 0;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return 0;
		}
		BlockPos pos = mc.player.blockPosition();
		String text = pos.getX() + " " + pos.getY() + " " + pos.getZ();
		mc.keyboardHandler.setClipboard(text);
		ToggleNotifications.info("Copied " + text + " to the clipboard.");
		return 1;
	}

	private static int excavate(String action) {
		if (!FraydClient.isRunning()) {
			return 0;
		}
		Excavator excavator = ModuleManager.get(Excavator.class);
		switch (action) {
			case "pos1" -> excavator.setPos(1);
			case "pos2" -> excavator.setPos(2);
			case "start" -> excavator.start();
			case "stop" -> excavator.stop("stopped");
			case "clear" -> {
				excavator.clearSelection();
				ToggleNotifications.info("Excavator: selection cleared.");
			}
			default -> ToggleNotifications.info("Usage: /excavate pos1 | pos2 | start | stop | clear");
		}
		return 1;
	}

	private static int vclip(double blocks) {
		if (!FraydClient.isRunning()) {
			return 0;
		}
		return VClip.run(blocks);
	}

	public static void registerNow() {
		CommandDispatcher<FabricClientCommandSource> dispatcher = ClientCommandManager.getActiveDispatcher();
		if (dispatcher != null) {
			register(dispatcher);
			ClientCommandManager.refreshCommandCompletions();
		}
	}

	private static int searchWeb(String query) {
		if (!FraydClient.isRunning()) {
			return 0;
		}
		return WebSearch.run(query);
	}
}
