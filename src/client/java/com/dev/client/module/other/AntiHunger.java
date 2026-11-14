package com.dev.client.module.other;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

public class AntiHunger extends Module {
	public AntiHunger() {
		super("AntiHunger", Category.CLIENT, "Uses up less hunger by hiding your jumps from the server.");
	}

	public void onMovePacket(ServerboundMovePlayerPacket packet) {
		if (!isEnabled() || ModuleManager.get(NoFall.class).isEnabled()) {
			return;
		}
		Access.setOnGround(packet, false);
	}
}
