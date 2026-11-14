package com.dev.client.hud;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.OptionalDouble;

public final class TpsTracker {
	private static final int SAMPLES = 5;
	private static final Deque<Double> RECENT = new ArrayDeque<>();
	private static long lastGameTime = -1;
	private static long lastNanos;

	private TpsTracker() {
	}

	public static void onTimeUpdate(long gameTime) {
		long now = System.nanoTime();
		if (lastGameTime >= 0 && gameTime > lastGameTime) {
			double seconds = (now - lastNanos) / 1.0E9;
			if (seconds > 0.25) {
				RECENT.addLast(Math.min(20.0, (gameTime - lastGameTime) / seconds));
				if (RECENT.size() > SAMPLES) {
					RECENT.removeFirst();
				}
			}
		} else if (gameTime < lastGameTime) {
			RECENT.clear();
		}
		lastGameTime = gameTime;
		lastNanos = now;
	}

	public static OptionalDouble tps() {
		return RECENT.stream().mapToDouble(Double::doubleValue).average();
	}

	public static void reset() {
		RECENT.clear();
		lastGameTime = -1;
	}
}
