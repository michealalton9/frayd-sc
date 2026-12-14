package com.dev.client.mixin;

import com.dev.client.hook.PacketHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
	@Inject(at = @At("TAIL"), method = "handleDamageEvent")
	private void frayd$combat(ClientboundDamageEventPacket packet, CallbackInfo info) {
		PacketHooks.afterDamageEvent(packet);
	}

	@Inject(at = @At("HEAD"), method = "handlePongResponse")
	private void frayd$ping(ClientboundPongResponsePacket packet, CallbackInfo info) {
		PacketHooks.pongResponse(packet);
	}

	@Inject(at = @At("TAIL"), method = "handleSetTime")
	private void frayd$trackTps(ClientboundSetTimePacket packet, CallbackInfo info) {
		PacketHooks.afterSetTime(packet);
	}

	@WrapOperation(method = "handleSetEntityMotion", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;lerpMotion(Lnet/minecraft/world/phys/Vec3;)V"))
	private void frayd$velocity(Entity entity, Vec3 movement, Operation<Void> original) {
		PacketHooks.entityMotion(entity, movement);
	}

	@Inject(at = @At("HEAD"), method = "handleMovePlayer")
	private void frayd$rubberband(ClientboundPlayerPositionPacket packet, CallbackInfo info) {
		PacketHooks.playerPosition(packet);
	}

	@Inject(at = @At("HEAD"), method = "handleMoveVehicle", cancellable = true)
	private void frayd$boatFly(ClientboundMoveVehiclePacket packet, CallbackInfo info) {
		if (PacketHooks.moveVehicle(packet)) {
			info.cancel();
		}
	}

	@Inject(at = @At("TAIL"), method = "handleExplosion")
	private void frayd$explosionVelocity(ClientboundExplodePacket packet, CallbackInfo info) {
		PacketHooks.afterExplosion(packet);
	}
}
