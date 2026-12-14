package com.dev.client.hook;

import com.dev.client.hud.CoordinateBlur;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.other.BlurBackground;
import com.dev.client.module.render.BetterTab;
import com.dev.client.module.render.NoRender;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

public final class GuiHooks {
	private GuiHooks() {
	}

	public static boolean hideVignette() {
		return NoRender.hides(NoRender.Target.VIGNETTE);
	}

	public static boolean hideSpyglass() {
		return NoRender.hides(NoRender.Target.SPYGLASS_OVERLAY);
	}

	public static boolean hidePortal() {
		return NoRender.hides(NoRender.Target.PORTAL_OVERLAY);
	}

	public static boolean hideNausea() {
		return NoRender.hides(NoRender.Target.NAUSEA);
	}

	public static boolean hideTextureOverlay(GuiGraphics graphics, Identifier texture) {
		return NoRender.hides(NoRender.Target.PUMPKIN_OVERLAY) && !texture.getPath().contains("powder_snow");
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	public static Object contextualInfo(Object original) {
		Enum<?> state = (Enum<?>) original;
		if (NoRender.hides(NoRender.Target.EXP_BAR) && state.name().equals("EXPERIENCE")) {
			return Enum.valueOf((Class) state.getDeclaringClass(), "EMPTY");
		}
		return original;
	}

	public static long tabSize(long original) {
		return ModuleManager.get(BetterTab.class).tabSize(original);
	}

	public static int tabColumnHeight(int original) {
		return ModuleManager.get(BetterTab.class).columnHeight(original);
	}

	public static int tabWidth(int width, int max) {
		return Math.min(ModuleManager.get(BetterTab.class).tabWidth(width), max);
	}

	public static Component tabName(PlayerInfo info) {
		return ModuleManager.get(BetterTab.class).name(info);
	}

	public static boolean tabPing(GuiGraphics graphics, int width, int x, int y, PlayerInfo info) {
		return ModuleManager.get(BetterTab.class).pingIcon(graphics, width, x, y, info);
	}

	public static int menuBlurriness(int original) {
		return BlurBackground.blurriness(original);
	}

	public static boolean transparentBackground(Screen screen, GuiGraphics graphics) {
		return BlurBackground.transparentBackground(screen, graphics);
	}

	public static void debugEntry(DebugScreenEntry entry, DebugScreenDisplayer displayer, Level level, LevelChunk client, LevelChunk server) {
		CoordinateBlur.display(entry, displayer, level, client, server);
	}

	public static void debugLine(GuiGraphics graphics, Font font, String text, int x, int y, int color, boolean shadow) {
		CoordinateBlur.drawLine(graphics, font, text, x, y, color, shadow);
	}
}
