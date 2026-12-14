package com.dev.client.hook;

import com.dev.client.hud.PingTracker;
import com.dev.client.hud.TpsTracker;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.combat.AimAssist;
import com.dev.client.module.combat.Velocity;
import com.dev.client.module.movement.BoatFly;
import com.dev.client.module.movement.Flight;
import com.dev.client.module.other.AntiHunger;
import com.dev.client.module.other.NoFall;
import com.dev.client.module.other.RubberNotif;
import com.dev.client.module.render.HitChams;
import com.dev.client.module.render.KillEffects;
import com.dev.client.module.render.LogOutEsp;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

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
		ModuleManager.get(KillEffects.class).onDamage(packet);
		ModuleManager.get(HitChams.class).onDamage(packet);
		ModuleManager.get(AimAssist.class).onDamage(packet);
		ModuleManager.get(Velocity.class).onDamage(packet);
	}

	public static void afterSetTime(ClientboundSetTimePacket packet) {
		TpsTracker.onTimeUpdate(packet.gameTime());
	}

	public static void pongResponse(ClientboundPongResponsePacket packet) {
		PingTracker.onPong(packet.time());
	}

	public static void playerPosition(ClientboundPlayerPositionPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.isSameThread()) {
			ModuleManager.get(RubberNotif.class).onPosition(packet);
		}
	}

	public static boolean moveVehicle(ClientboundMoveVehiclePacket packet) {
		return ModuleManager.get(BoatFly.class).cancelsServerPackets();
	}

	public static void entityMotion(Entity entity, Vec3 movement) {
		Minecraft mc = Minecraft.getInstance();
		if (entity == mc.player) {
			movement = ModuleManager.get(Velocity.class).knockback(mc.player, movement);
		}
		entity.lerpMotion(movement);
	}

	public static void afterExplosion(ClientboundExplodePacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			ModuleManager.get(Velocity.class).afterExplosion(mc.player, packet);
		}
	}
}
