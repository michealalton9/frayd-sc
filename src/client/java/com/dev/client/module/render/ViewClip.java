package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import net.minecraft.client.Minecraft;

public class ViewClip extends Module {
	public ViewClip() {
		super("ViewClip", Category.RENDER, "Lets the third-person camera pass through blocks.");
	}

	@Override
	protected void onEnable() {
		SmartCull.sync(Minecraft.getInstance());
	}

	@Override
	protected void onDisable() {
		SmartCull.sync(Minecraft.getInstance());
	}

	public boolean clipsCamera(Minecraft mc) {
		return isEnabled() && !mc.options.getCameraType().isFirstPerson();
	}
}
