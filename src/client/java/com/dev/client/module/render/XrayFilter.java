package com.dev.client.module.render;

import com.dev.client.hook.SodiumSupport;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

public final class XrayFilter {
	private static final State OFF = new State(false, false, true, Set.of());
	private static volatile State state = OFF;

	private XrayFilter() {
	}

	public static boolean isActive() {
		return state.active();
	}

	public static boolean isVisible(BlockState block) {
		State current = state;
		return !current.hideAll() && current.blocks().contains(block.getBlock()) == current.whitelist();
	}

	public static void warnUnsupportedSodium() {
		if (SodiumSupport.isInstalled() && !SodiumSupport.isSupported()) {
			ToggleNotifications.info("Xray only works with Sodium " + SodiumSupport.VERSION + ", so blocks won't be hidden with this Sodium version.");
		}
	}

	public static void sync(Minecraft mc) {
		Xray xray = ModuleManager.get(Xray.class);
		XrayBrute brute = ModuleManager.get(XrayBrute.class);
		boolean active = xray.isEnabled() || brute.isEnabled();
		State next = active ? new State(true, brute.isEnabled(), xray.isWhitelist(), xray.blockSet()) : OFF;
		if (!next.equals(state)) {
			state = next;
			if (mc.level != null) {
				mc.levelRenderer.allChanged();
			}
		}
	}

	private record State(boolean active, boolean hideAll, boolean whitelist, Set<Block> blocks) {
	}
}
