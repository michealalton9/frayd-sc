package com.dev.client.module.render;

import com.dev.client.module.render.StructureVersion.Detection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.server.network.EventLoopGroupHolder;

final class ServerVersionProbe {
	private static final long TIMEOUT_MILLIS = 10_000;

	private ServerStatusPinger pinger;
	private ServerData probe;
	private long started;
	private boolean done;
	private Detection result;

	void reset() {
		close();
		this.done = false;
		this.result = null;
	}

	boolean isDone() {
		return this.done;
	}

	Detection result() {
		return this.result;
	}

	void tick(Minecraft mc) {
		if (this.done) {
			return;
		}
		if (mc.getSingleplayerServer() != null) {
			finish(new Detection(StructureVersion.V1_21, "singleplayer"));
			return;
		}
		ServerData server = mc.getCurrentServer();
		if (server == null) {
			return;
		}
		if (this.probe == null && pinged(server)) {
			finish(StructureVersion.detect(server.version.getString(), server.protocol));
			return;
		}
		if (this.probe == null) {
			start(mc, server);
			return;
		}
		this.pinger.tick();
		if (pinged(this.probe)) {
			finish(StructureVersion.detect(this.probe.version.getString(), this.probe.protocol));
		} else if (this.probe.state() == ServerData.State.UNREACHABLE || System.currentTimeMillis() - this.started > TIMEOUT_MILLIS) {
			finish(null);
		}
	}

	private void start(Minecraft mc, ServerData server) {
		this.probe = new ServerData(server.name, server.ip, ServerData.Type.OTHER);
		this.pinger = new ServerStatusPinger();
		this.started = System.currentTimeMillis();
		try {
			this.pinger.pingServer(this.probe, () -> {
			}, () -> {
			}, EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
		} catch (Exception e) {
			finish(null);
		}
	}

	private static boolean pinged(ServerData server) {
		return server.state() == ServerData.State.SUCCESSFUL || server.state() == ServerData.State.INCOMPATIBLE;
	}

	private void finish(Detection detection) {
		this.result = detection;
		this.done = true;
		close();
	}

	private void close() {
		if (this.pinger != null) {
			this.pinger.removeAll();
		}
		this.pinger = null;
		this.probe = null;
	}
}
