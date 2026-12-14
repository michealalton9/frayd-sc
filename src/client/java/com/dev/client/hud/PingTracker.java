package com.dev.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.Deque;

public final class PingTracker {
	private static final int INTERVAL_TICKS = 20;
	private static final long TIMEOUT_MILLIS = 5000;
	private static final long STALE_MILLIS = 10000;
	private static final int SAMPLES = 4;
	private static final Deque<Long> RECENT = new ArrayDeque<>();
	private static volatile long pending = -1;
	private static volatile long lastPong = -1;
	private static int ticks;

	private PingTracker() {
	}

	public static void tick(Minecraft mc) {
		ClientPacketListener connection = mc.getConnection();
		if (connection == null || mc.player == null || !HudSettings.PING_HUD.get() || ++ticks < INTERVAL_TICKS) {
			return;
		}
		ticks = 0;
		long now = Util.getMillis();
		if (pending >= 0 && now - pending < TIMEOUT_MILLIS) {
			return;
		}
		pending = now;
		connection.send(new ServerboundPingRequestPacket(now));
	}

	public static void onPong(long time) {
		if (time != pending) {
			return;
		}
		long now = Util.getMillis();
		pending = -1;
		synchronized (RECENT) {
			RECENT.addLast(Math.max(0, now - time));
			if (RECENT.size() > SAMPLES) {
				RECENT.removeFirst();
			}
		}
		lastPong = now;
	}

	public static int latency(int fallback) {
		if (lastPong < 0 || Util.getMillis() - lastPong > STALE_MILLIS) {
			return fallback;
		}
		synchronized (RECENT) {
			return (int) Math.round(RECENT.stream().mapToLong(Long::longValue).average().orElse(fallback));
		}
	}

	public static void reset() {
		pending = -1;
		lastPong = -1;
		ticks = 0;
		synchronized (RECENT) {
			RECENT.clear();
		}
	}
}
