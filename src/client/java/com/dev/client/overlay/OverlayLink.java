package com.dev.client.overlay;

import net.minecraft.util.Util;

import java.nio.ByteBuffer;

public final class OverlayLink {
	private OverlayLink() {
	}

	public static boolean isSupported() {
		return switch (Util.getPlatform()) {
			case OSX -> MacOverlay.isSupported();
			case WINDOWS -> true;
			default -> false;
		};
	}

	public static boolean isRunning() {
		return switch (Util.getPlatform()) {
			case OSX -> MacOverlay.isRunning();
			case WINDOWS -> WindowsOverlay.isRunning();
			default -> false;
		};
	}

	public static boolean start() {
		return switch (Util.getPlatform()) {
			case OSX -> MacOverlay.start();
			case WINDOWS -> WindowsOverlay.start();
			default -> false;
		};
	}

	public static void stop() {
		switch (Util.getPlatform()) {
			case OSX -> MacOverlay.stop();
			case WINDOWS -> WindowsOverlay.stop();
			default -> {
			}
		}
	}

	static boolean wantsBgra() {
		return Util.getPlatform() == Util.OS.WINDOWS;
	}

	static void writeFrame(ByteBuffer pixels, int width, int height) {
		switch (Util.getPlatform()) {
			case OSX -> MacOverlay.writeFrame(pixels, width, height);
			case WINDOWS -> WindowsOverlay.writeFrame(pixels, width, height);
			default -> {
			}
		}
	}
}
