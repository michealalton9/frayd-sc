package com.dev.client.mixin;

import com.dev.client.hook.PacketHooks;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientCommonPacketListenerImplMixin {
	@Inject(method = "send", at = @At("HEAD"))
	private void frayd$editOutgoing(Packet<?> packet, CallbackInfo ci) {
		PacketHooks.beforeSend(packet);
	}
}
