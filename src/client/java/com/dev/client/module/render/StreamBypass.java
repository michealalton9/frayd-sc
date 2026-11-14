package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.overlay.OverlayLink;
import com.dev.client.setting.BooleanSetting;
import com.mojang.blaze3d.platform.Monitor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

public class StreamBypass extends Module {
	private static final long RESTART_MILLIS = 3000;
	private static final int FALLBACK_RATE = 120;

	private final BooleanSetting lowLatency = register(new BooleanSetting("Low Latency", true));

	private long lastStartAttempt;
	private boolean warnedFullscreen;

	public StreamBypass() {
		super("StreamBypass", Category.CLIENT, "Renders all client UI, like toggles and the HUD, outside of the game so it never shows on stream.");
	}

	public double updateRate() {
		Monitor monitor = Minecraft.getInstance().getWindow().findBestMonitor();
		int refresh = monitor == null ? 0 : monitor.getCurrentMode().getRefreshRate();
		return refresh > 0 ? refresh : FALLBACK_RATE;
	}

	public boolean lowLatency() {
		return this.lowLatency.get();
	}

	@Override
	protected void onEnable() {
		if (!OverlayLink.isSupported()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				mc.player.displayClientMessage(Component.literal("§cStreamBypass only works on macOS and Windows."), true);
			}
			setEnabled(false);
			return;
		}
		this.lastStartAttempt = System.currentTimeMillis();
		OverlayLink.start();
		this.warnedFullscreen = false;
		warnFullscreen();
	}

	@Override
	protected void onDisable() {
		OverlayLink.stop();
	}

	public void keepAlive() {
		if (isEnabled() && !OverlayLink.isRunning() && System.currentTimeMillis() - this.lastStartAttempt > RESTART_MILLIS) {
			this.lastStartAttempt = System.currentTimeMillis();
			OverlayLink.start();
		}
		if (isEnabled()) {
			warnFullscreen();
		}
	}

	private void warnFullscreen() {
		Minecraft mc = Minecraft.getInstance();
		if (Util.getPlatform() != Util.OS.WINDOWS || !mc.getWindow().isFullscreen()) {
			this.warnedFullscreen = false;
			return;
		}
		if (!this.warnedFullscreen && mc.player != null) {
			mc.player.displayClientMessage(Component.literal("§cPlease exit fullscreen! Visuals WILL NOT SHOW in fullscreen!"), true);
			this.warnedFullscreen = true;
		}
	}
}
