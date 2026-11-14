package com.dev.client.mixin;

import com.dev.client.hook.PacketHooks;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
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

	@Inject(at = @At("TAIL"), method = "handleSetTime")
	private void frayd$trackTps(ClientboundSetTimePacket packet, CallbackInfo info) {
		PacketHooks.afterSetTime(packet);
	}
}
