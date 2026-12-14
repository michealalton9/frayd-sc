package com.dev.client.module.render;

import com.dev.client.hook.SodiumSupport;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

public final class XrayFilter {
	private static final State OFF = new State(false, false, true, Set.of(), false, true, Set.of());
	private static volatile State state = OFF;

	private XrayFilter() {
	}

	public static boolean isActive() {
		State current = state;
		return current.xray() || current.remover();
	}

	public static boolean isXray() {
		return state.xray();
	}

	public static boolean isVisible(BlockState block) {
		State current = state;
		Block type = block.getBlock();
		if (current.xray() && (current.hideAll() || current.blocks().contains(type) != current.whitelist())) {
			return false;
		}
		return !current.remover() || current.removed().contains(type) != current.removeListed();
	}

	public static void warnUnsupportedSodium() {
		if (SodiumSupport.isInstalled() && !SodiumSupport.isSupported()) {
			ToggleNotifications.info("Xray and BlockRemover only work with Sodium " + SodiumSupport.versionList() + ", so blocks won't be hidden with this Sodium version.");
		}
	}

	public static void sync(Minecraft mc) {
		Xray xray = ModuleManager.get(Xray.class);
		XrayBrute brute = ModuleManager.get(XrayBrute.class);
		BlockRemover remover = ModuleManager.get(BlockRemover.class);
		boolean xrayOn = xray.isEnabled() || brute.isEnabled();
		boolean removerOn = remover.isEnabled();
		State next = xrayOn || removerOn
				? new State(xrayOn, brute.isEnabled(), xray.isWhitelist(), xrayOn ? xray.blockSet() : Set.of(),
						removerOn, remover.isWhitelist(), removerOn ? remover.blockSet() : Set.of())
				: OFF;
		if (!next.equals(state)) {
			state = next;
			if (mc.level != null) {
				mc.levelRenderer.allChanged();
			}
		}
	}

	private record State(boolean xray, boolean hideAll, boolean whitelist, Set<Block> blocks,
			boolean remover, boolean removeListed, Set<Block> removed) {
	}
}
