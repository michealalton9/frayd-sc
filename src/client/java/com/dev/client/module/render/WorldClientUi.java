package com.dev.client.module.render;

import com.dev.client.gui.WorldUi;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import net.minecraft.client.Minecraft;

public class WorldClientUi extends Module {
	public WorldClientUi() {
		super("3D Client UI", Category.WORLD, "Opens the menu floating in the world in front of you, so you can keep moving while you use it.");
	}

	@Override
	protected void onDisable() {
		WorldUi.leave(Minecraft.getInstance());
	}
}
