package com.dev.client.module;

import com.dev.client.hook.Access;
import com.dev.client.hud.HudSettings;
import com.dev.client.hud.NotificationMode;
import com.dev.client.module.other.NoHack;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.List;

public final class ToggleNotifications {
	private static final long POPUP_MILLIS = 2000;
	private static final long FADE_MILLIS = 500;
	private static final int HOTBAR_HALF_WIDTH = 91;
	private static final int HEALTH_BAR_OFFSET = 39;
	private static final int BRAND_COLOR = 0xF99214;
	private static final int ON_COLOR = 0x55FF55;
	private static final int OFF_COLOR = 0xFF5555;

	private static GuiMessage lastChatMessage;
	private static String popupName;
	private static boolean popupOn;
	private static long popupShownAt;

	private ToggleNotifications() {
	}

	public static void send(Module module) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || NoHack.isActive()) {
			return;
		}
		switch (HudSettings.NOTIFICATIONS.get()) {
			case IN_CHAT -> {
				if (OverlayRenderer.isActive()) {
					showPopup(module);
				} else {
					String state = module.isEnabled() ? "§aOn" : "§cOff";
					sendToChat(mc.gui.getChat(), Component.literal("[")
							.append(Component.literal("Frayd").withColor(BRAND_COLOR))
							.append(Component.literal("] Toggled: §5" + module.getName() + " " + state)));
				}
			}
			case POPUP -> showPopup(module);
			case OFF -> {
			}
		}
	}

	public static void info(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.gui.getChat().addMessage(Component.literal("[")
					.append(Component.literal("Frayd").withColor(BRAND_COLOR))
					.append(Component.literal("] " + text)));
			lastChatMessage = null;
		}
	}

	public static void renderPopup(GuiGraphics graphics) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (popupName == null || player == null) {
			return;
		}
		long age = System.currentTimeMillis() - popupShownAt;
		if (age > POPUP_MILLIS) {
			popupName = null;
			return;
		}
		int alpha = Math.round(Mth.clamp((POPUP_MILLIS - age) / (float) FADE_MILLIS, 0.0F, 1.0F) * 255);
		if (alpha < 8) {
			return;
		}
		TextRenderer text = TextRenderer.hud();
		String prefix = "Toggled: " + popupName + " ";
		String state = popupOn ? "On" : "Off";
		int x = graphics.guiWidth() / 2 - HOTBAR_HALF_WIDTH;
		int y = armorRowY(player, graphics.guiHeight()) - text.lineHeight() - 1;
		text.draw(graphics, prefix, x, y, ARGB.color(alpha, 0xFFFFFF), true);
		text.draw(graphics, state, x + text.width(prefix), y, ARGB.color(alpha, popupOn ? ON_COLOR : OFF_COLOR), true);
	}

	private static void showPopup(Module module) {
		popupName = module.getName();
		popupOn = module.isEnabled();
		popupShownAt = System.currentTimeMillis();
	}

	private static int armorRowY(LocalPlayer player, int screenHeight) {
		float maxHealth = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH), player.getHealth());
		int absorption = Mth.ceil(player.getAbsorptionAmount());
		int rows = Mth.ceil((maxHealth + absorption) / 2.0F / 10.0F);
		int rowHeight = Math.max(10 - (rows - 2), 3);
		return screenHeight - HEALTH_BAR_OFFSET - (rows - 1) * rowHeight - 10;
	}

	private static void sendToChat(ChatComponent chat, Component message) {
		List<GuiMessage> messages = Access.allMessages(chat);
		if (lastChatMessage != null && !messages.isEmpty() && messages.getFirst() == lastChatMessage) {
			messages.removeFirst();
			Access.refreshTrimmedMessages(chat);
		}
		chat.addMessage(message);
		lastChatMessage = messages.isEmpty() ? null : messages.getFirst();
	}
}
