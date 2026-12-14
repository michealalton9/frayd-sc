package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.other.NotMyFriendlies;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;

public class BetterTab extends Module {
	private final NumberSetting tabSize = register(new NumberSetting("Tablist Size", 100, 1, 1000, 1, ""));
	private final NumberSetting tabHeight = register(new NumberSetting("Column Height", 20, 1, 1000, 1, ""));
	private final BooleanSetting self = register(new BooleanSetting("Highlight Self", true));
	private final ColorSetting selfColor = register(new ColorSetting("Self Color", 0xFFFA821E).opaque());
	private final BooleanSetting friends = register(new BooleanSetting("Highlight Friends", true));
	private final ColorSetting friendColor = register(new ColorSetting("Friend Color", 0xFF00FFB4).opaque());
	private final BooleanSetting accurateLatency = register(new BooleanSetting("Accurate Latency", true));
	private final BooleanSetting gamemode = register(new BooleanSetting("Gamemode", false));

	public BetterTab() {
		super("BetterTab", Category.WORLD, "Various improvements to the tab list: more players, taller columns, highlights and exact ping.");
		this.selfColor.visibleWhen(this.self::get);
		this.friendColor.visibleWhen(this.friends::get);
	}

	public long tabSize(long original) {
		return isEnabled() ? this.tabSize.get().longValue() : original;
	}

	public int columnHeight(int original) {
		return isEnabled() ? this.tabHeight.get().intValue() : original;
	}

	public int tabWidth(int width) {
		return isEnabled() && this.accurateLatency.get() ? width + 30 : width;
	}

	public Component name(PlayerInfo info) {
		if (!isEnabled()) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		Component name = info.getTabListDisplayName();
		if (name == null) {
			name = Component.literal(info.getProfile().name());
		}
		Integer color = null;
		if (this.self.get() && mc.player != null && info.getProfile().id().equals(mc.player.getGameProfile().id())) {
			color = this.selfColor.get();
		} else if (this.friends.get() && NotMyFriendlies.listed(info.getProfile().name())) {
			color = this.friendColor.get();
		}
		if (color != null) {
			String text = name.getString();
			for (ChatFormatting format : ChatFormatting.values()) {
				if (TextColor.fromLegacyFormat(format) != null) {
					text = text.replace(format.toString(), "");
				}
			}
			name = Component.literal(text).setStyle(name.getStyle().withColor(TextColor.fromRgb(color & 0xFFFFFF)));
		}
		if (this.gamemode.get()) {
			GameType mode = info.getGameMode();
			String label = mode == null ? "?" : switch (mode) {
				case SPECTATOR -> "Sp";
				case SURVIVAL -> "S";
				case CREATIVE -> "C";
				case ADVENTURE -> "A";
			};
			MutableComponent text = Component.literal("");
			text.append(name);
			text.append(" [" + label + "]");
			name = text;
		}
		return name;
	}

	public boolean pingIcon(GuiGraphics graphics, int width, int x, int y, PlayerInfo info) {
		if (!isEnabled() || !this.accurateLatency.get()) {
			return false;
		}
		Font font = Minecraft.getInstance().font;
		int latency = Mth.clamp(info.getLatency(), 0, 9999);
		int color = latency < 150 ? 0xFF00E970 : latency < 300 ? 0xFFE7D020 : 0xFFD74238;
		String text = latency + "ms";
		graphics.drawString(font, text, x + width - font.width(text), y, color);
		return true;
	}
}
