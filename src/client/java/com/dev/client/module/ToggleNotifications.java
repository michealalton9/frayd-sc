package com.dev.client.module;

import com.dev.client.hook.Access;
import com.dev.client.hud.HudSettings;
import com.dev.client.hud.NotificationMode;
import com.dev.client.module.other.NoHack;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.List;

public final class ToggleNotifications {
	private static final long POPUP_MILLIS = 2000;
	private static final long FADE_MILLIS = 500;
	private static final int HOTBAR_HALF_WIDTH = 91;
	private static final int HEALTH_BAR_OFFSET = 39;
	private static final int BRAND_COLOR = 0xF99214;
	private static final int ON_COLOR = 0x55FF55;
	private static final int OFF_COLOR = 0xFF5555;
	private static final int NOTICE_COLOR = 0xFFAA55;

	private static GuiMessage lastChatMessage;
	private static List<Module> group;
	private static List<Toggle> popup;
	private static String popupNotice;
	private static long popupShownAt;

	private ToggleNotifications() {
	}

	public static void beginGroup() {
		group = new ArrayList<>();
	}

	public static void endGroup() {
		List<Module> modules = group;
		group = null;
		if (modules != null && !modules.isEmpty()) {
			show(modules);
		}
	}

	public static void send(Module module) {
		if (group != null) {
			if (!group.contains(module)) {
				group.add(module);
			}
			return;
		}
		show(List.of(module));
	}

	private static void show(List<Module> modules) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || NoHack.isActive()) {
			return;
		}
		switch (HudSettings.NOTIFICATIONS.get()) {
			case IN_CHAT -> {
				if (OverlayRenderer.isActive()) {
					showPopup(modules);
				} else {
					MutableComponent message = prefix().append(Component.literal(toggledPrefix()));
					for (int i = 0; i < modules.size(); i++) {
						Module module = modules.get(i);
						if (i > 0) {
							message.append(Component.literal("§r, "));
						}
						message.append(Component.literal("§5" + module.displayName() + " " + (module.isEnabled() ? "§a" + Lang.get("Toggle", "On") : "§c" + Lang.get("Toggle", "Off"))));
					}
					sendToChat(mc.gui.getChat(), message);
				}
			}
			case POPUP -> showPopup(modules);
			case OFF -> {
			}
		}
	}

	public static void notice(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || NoHack.isActive()) {
			return;
		}
		if (HudSettings.NOTIFICATIONS.get() == NotificationMode.POPUP || OverlayRenderer.isActive()) {
			popup = null;
			popupNotice = text;
			popupShownAt = System.currentTimeMillis();
		} else {
			sendToChat(mc.gui.getChat(), prefix().append(Component.literal(text).withColor(NOTICE_COLOR)));
		}
	}

	public static void info(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.gui.getChat().addMessage(prefix().append(Component.literal(text)));
			lastChatMessage = null;
		}
	}

	public static MutableComponent prefix() {
		return Component.literal("[")
				.append(Component.literal("Frayd").withColor(BRAND_COLOR))
				.append(Component.literal("] "));
	}

	public static void renderPopup(GuiGraphics graphics) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (popup == null && popupNotice == null || player == null) {
			return;
		}
		long age = System.currentTimeMillis() - popupShownAt;
		if (age > POPUP_MILLIS) {
			popup = null;
			popupNotice = null;
			return;
		}
		int alpha = Math.round(Mth.clamp((POPUP_MILLIS - age) / (float) FADE_MILLIS, 0.0F, 1.0F) * 255);
		if (alpha < 8) {
			return;
		}
		TextRenderer text = TextRenderer.hud();
		int white = ARGB.color(alpha, 0xFFFFFF);
		int x = graphics.guiWidth() / 2 - HOTBAR_HALF_WIDTH;
		int y = armorRowY(player, graphics.guiHeight()) - text.lineHeight() - 1;
		if (popupNotice != null) {
			drawPart(graphics, text, popupNotice, x, y, ARGB.color(alpha, NOTICE_COLOR));
			return;
		}
		x = drawPart(graphics, text, toggledPrefix(), x, y, white);
		for (int i = 0; i < popup.size(); i++) {
			Toggle toggle = popup.get(i);
			if (i > 0) {
				x = drawPart(graphics, text, ", ", x, y, white);
			}
			x = drawPart(graphics, text, toggle.name() + " ", x, y, white);
			x = drawPart(graphics, text, Lang.get("Toggle", toggle.on() ? "On" : "Off"), x, y, ARGB.color(alpha, toggle.on() ? ON_COLOR : OFF_COLOR));
		}
	}

	private static String toggledPrefix() {
		String prefix = Lang.get("Toggled:");
		return prefix.isEmpty() ? "" : prefix + " ";
	}

	private static int drawPart(GuiGraphics graphics, TextRenderer text, String part, int x, int y, int color) {
		text.draw(graphics, part, x, y, color, true);
		return x + text.width(part);
	}

	private static void showPopup(List<Module> modules) {
		popupNotice = null;
		popup = modules.stream().map(module -> new Toggle(module.displayName(), module.isEnabled())).toList();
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

	private record Toggle(String name, boolean on) {
	}
}
