package com.dev.client.setting;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Set;

public class ItemListSetting extends RegistryListSetting<Item> {
	public ItemListSetting(String name) {
		super(name, BuiltInRegistries.ITEM, item -> item != Items.AIR, Set.of());
	}
}
