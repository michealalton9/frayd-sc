package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BlockListSetting;
import com.dev.client.setting.EnumSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;

import java.util.Set;

public class BlockRemover extends Module {
	private final EnumSetting<ItemLocator.ListMode> mode = register(new EnumSetting<>("Mode", ItemLocator.ListMode.WHITELIST));
	private final BlockListSetting blocks = register(new BlockListSetting("Blocks", Set.of()));

	public BlockRemover() {
		super("BlockRemover", Category.WORLD, "Makes the blocks you pick invisible. Only for you: they're still there and still solid.");
	}

	@Override
	protected void onEnable() {
		XrayFilter.sync(Minecraft.getInstance());
		XrayFilter.warnUnsupportedSodium();
	}

	@Override
	protected void onDisable() {
		XrayFilter.sync(Minecraft.getInstance());
	}

	public boolean isWhitelist() {
		return this.mode.get() == ItemLocator.ListMode.WHITELIST;
	}

	public Set<Block> blockSet() {
		return Set.copyOf(this.blocks.get());
	}
}
