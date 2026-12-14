package com.dev.client.module.render;

import com.dev.client.config.FraydConfig;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.overlay.OverlayLink;
import com.dev.client.setting.BooleanSetting;
import com.mojang.blaze3d.platform.Monitor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

public class StreamBypass extends Module {
	private static final long RESTART_MILLIS = 3000;
	private static final int FALLBACK_RATE = 120;
	private static final int PANIC_PRESSES = 5;
	private static final long PANIC_MILLIS = 1000;

	private final BooleanSetting lowLatency = register(new BooleanSetting("Low Latency", true));

	private long lastStartAttempt;
	private boolean warnedFullscreen;
	private final long[] panicTimes = new long[PANIC_PRESSES];
	private int panicCount;
	private String shownProblem;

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
				mc.player.displayClientMessage(Component.literal("§cStreamBypass only works on macOS, Windows and Linux (X11)."), true);
			}
			setEnabled(false);
			return;
		}
		this.lastStartAttempt = System.currentTimeMillis();
		OverlayLink.start();
		this.warnedFullscreen = false;
		this.shownProblem = null;
		warnFullscreen();
		if (!OverlayLink.hidesFromScreenCapture()) {
			ToggleNotifications.info("On Linux, StreamBypass only hides from Window Capture. Screen or Display Capture will show your visuals.");
		}
	}

	@Override
	protected void onDisable() {
		OverlayLink.stop();
	}

	public void panicKey(int key) {
		if (key != GLFW.GLFW_KEY_RIGHT_SHIFT) {
			this.panicCount = 0;
			return;
		}
		long now = System.currentTimeMillis();
		this.panicTimes[this.panicCount % PANIC_PRESSES] = now;
		this.panicCount++;
		if (this.panicCount < PANIC_PRESSES) {
			return;
		}
		long oldest = this.panicTimes[this.panicCount % PANIC_PRESSES];
		if (now - oldest > PANIC_MILLIS) {
			return;
		}
		this.panicCount = 0;
		if (!isSwitchedOn()) {
			return;
		}
		setEnabled(false);
		FraydConfig.save();
		ToggleNotifications.info("StreamBypass turned off (Right Shift pressed 5 times).");
	}

	public void keepAlive() {
		if (isEnabled() && !OverlayLink.isRunning() && System.currentTimeMillis() - this.lastStartAttempt > RESTART_MILLIS) {
			this.lastStartAttempt = System.currentTimeMillis();
			OverlayLink.start();
		}
		if (isEnabled()) {
			warnFullscreen();
			warnProblem();
		}
	}

	private void warnProblem() {
		String problem = OverlayLink.problem();
		Minecraft mc = Minecraft.getInstance();
		if (problem == null || problem.equals(this.shownProblem) || mc.player == null) {
			return;
		}
		this.shownProblem = problem;
		mc.player.displayClientMessage(Component.literal("§c" + problem), true);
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
