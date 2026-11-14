package com.dev.client.hook;

import com.dev.client.hud.TpsTracker;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.Flight;
import com.dev.client.module.other.AntiHunger;
import com.dev.client.module.other.NoFall;
import com.dev.client.module.render.LogOutEsp;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

public final class PacketHooks {
	private PacketHooks() {
	}

	public static void beforeSend(Packet<?> packet) {
		if (packet instanceof ServerboundMovePlayerPacket move) {
			ModuleManager.get(NoFall.class).onMovePacket(move);
			ModuleManager.get(AntiHunger.class).onMovePacket(move);
			ModuleManager.get(Flight.class).onMovePacket(move);
		}
	}

	public static void afterDamageEvent(ClientboundDamageEventPacket packet) {
		ModuleManager.get(LogOutEsp.class).onDamage(packet);
	}

	public static void afterSetTime(ClientboundSetTimePacket packet) {
		TpsTracker.onTimeUpdate(packet.gameTime());
	}
}
