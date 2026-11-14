package com.dev.client.setting;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import java.util.Set;

public class BlockListSetting extends RegistryListSetting<Block> {
	public BlockListSetting(String name, Set<Block> defaults) {
		super(name, BuiltInRegistries.BLOCK, block -> !block.defaultBlockState().isAir(), defaults);
	}
}
