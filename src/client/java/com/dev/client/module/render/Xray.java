package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BlockListSetting;
import com.dev.client.setting.EnumSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

public class Xray extends Module {
	private static final Set<Block> ORES = Set.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
			Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.REDSTONE_ORE,
			Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
			Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.NETHER_GOLD_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.ANCIENT_DEBRIS);

	private final EnumSetting<ItemLocator.ListMode> mode = register(new EnumSetting<>("Mode", ItemLocator.ListMode.WHITELIST));
	private final BlockListSetting blocks = register(new BlockListSetting("Blocks", ORES));

	public Xray() {
		super("Xray", Category.WORLD, "Hides every block except the ones you pick, so ores show through the ground.");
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
