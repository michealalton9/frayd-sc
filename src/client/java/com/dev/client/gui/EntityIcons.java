package com.dev.client.gui;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

import java.util.Map;

public final class EntityIcons {
	private static final Map<EntityType<?>, Item> ICONS = Map.ofEntries(
			Map.entry(EntityType.ACACIA_BOAT, Items.ACACIA_BOAT),
			Map.entry(EntityType.ACACIA_CHEST_BOAT, Items.ACACIA_CHEST_BOAT),
			Map.entry(EntityType.AREA_EFFECT_CLOUD, Items.LINGERING_POTION),
			Map.entry(EntityType.ARMOR_STAND, Items.ARMOR_STAND),
			Map.entry(EntityType.ARROW, Items.ARROW),
			Map.entry(EntityType.BAMBOO_CHEST_RAFT, Items.BAMBOO_CHEST_RAFT),
			Map.entry(EntityType.BAMBOO_RAFT, Items.BAMBOO_RAFT),
			Map.entry(EntityType.BIRCH_BOAT, Items.BIRCH_BOAT),
			Map.entry(EntityType.BIRCH_CHEST_BOAT, Items.BIRCH_CHEST_BOAT),
			Map.entry(EntityType.BLOCK_DISPLAY, Items.GRASS_BLOCK),
			Map.entry(EntityType.WIND_CHARGE, Items.WIND_CHARGE),
			Map.entry(EntityType.CHERRY_BOAT, Items.CHERRY_BOAT),
			Map.entry(EntityType.CHERRY_CHEST_BOAT, Items.CHERRY_CHEST_BOAT),
			Map.entry(EntityType.CHEST_MINECART, Items.CHEST_MINECART),
			Map.entry(EntityType.COMMAND_BLOCK_MINECART, Items.COMMAND_BLOCK_MINECART),
			Map.entry(EntityType.DARK_OAK_BOAT, Items.DARK_OAK_BOAT),
			Map.entry(EntityType.DARK_OAK_CHEST_BOAT, Items.DARK_OAK_CHEST_BOAT),
			Map.entry(EntityType.DRAGON_FIREBALL, Items.DRAGON_BREATH),
			Map.entry(EntityType.EGG, Items.EGG),
			Map.entry(EntityType.ENDER_PEARL, Items.ENDER_PEARL),
			Map.entry(EntityType.END_CRYSTAL, Items.END_CRYSTAL),
			Map.entry(EntityType.EVOKER_FANGS, Items.EVOKER_SPAWN_EGG),
			Map.entry(EntityType.EXPERIENCE_BOTTLE, Items.EXPERIENCE_BOTTLE),
			Map.entry(EntityType.EXPERIENCE_ORB, Items.EXPERIENCE_BOTTLE),
			Map.entry(EntityType.EYE_OF_ENDER, Items.ENDER_EYE),
			Map.entry(EntityType.FALLING_BLOCK, Items.SAND),
			Map.entry(EntityType.FIREBALL, Items.FIRE_CHARGE),
			Map.entry(EntityType.FIREWORK_ROCKET, Items.FIREWORK_ROCKET),
			Map.entry(EntityType.FURNACE_MINECART, Items.FURNACE_MINECART),
			Map.entry(EntityType.GLOW_ITEM_FRAME, Items.GLOW_ITEM_FRAME),
			Map.entry(EntityType.HOPPER_MINECART, Items.HOPPER_MINECART),
			Map.entry(EntityType.ITEM, Items.DIAMOND),
			Map.entry(EntityType.ITEM_DISPLAY, Items.ITEM_FRAME),
			Map.entry(EntityType.ITEM_FRAME, Items.ITEM_FRAME),
			Map.entry(EntityType.JUNGLE_BOAT, Items.JUNGLE_BOAT),
			Map.entry(EntityType.JUNGLE_CHEST_BOAT, Items.JUNGLE_CHEST_BOAT),
			Map.entry(EntityType.LEASH_KNOT, Items.LEAD),
			Map.entry(EntityType.LIGHTNING_BOLT, Items.LIGHTNING_ROD),
			Map.entry(EntityType.MANGROVE_BOAT, Items.MANGROVE_BOAT),
			Map.entry(EntityType.MANGROVE_CHEST_BOAT, Items.MANGROVE_CHEST_BOAT),
			Map.entry(EntityType.MANNEQUIN, Items.PLAYER_HEAD),
			Map.entry(EntityType.MARKER, Items.STRUCTURE_VOID),
			Map.entry(EntityType.MINECART, Items.MINECART),
			Map.entry(EntityType.OAK_BOAT, Items.OAK_BOAT),
			Map.entry(EntityType.OAK_CHEST_BOAT, Items.OAK_CHEST_BOAT),
			Map.entry(EntityType.OMINOUS_ITEM_SPAWNER, Items.OMINOUS_TRIAL_KEY),
			Map.entry(EntityType.PAINTING, Items.PAINTING),
			Map.entry(EntityType.PALE_OAK_BOAT, Items.PALE_OAK_BOAT),
			Map.entry(EntityType.PALE_OAK_CHEST_BOAT, Items.PALE_OAK_CHEST_BOAT),
			Map.entry(EntityType.SPLASH_POTION, Items.SPLASH_POTION),
			Map.entry(EntityType.LINGERING_POTION, Items.LINGERING_POTION),
			Map.entry(EntityType.SHULKER_BULLET, Items.SHULKER_SHELL),
			Map.entry(EntityType.SMALL_FIREBALL, Items.FIRE_CHARGE),
			Map.entry(EntityType.SNOWBALL, Items.SNOWBALL),
			Map.entry(EntityType.SPAWNER_MINECART, Items.SPAWNER),
			Map.entry(EntityType.SPECTRAL_ARROW, Items.SPECTRAL_ARROW),
			Map.entry(EntityType.SPRUCE_BOAT, Items.SPRUCE_BOAT),
			Map.entry(EntityType.SPRUCE_CHEST_BOAT, Items.SPRUCE_CHEST_BOAT),
			Map.entry(EntityType.TEXT_DISPLAY, Items.NAME_TAG),
			Map.entry(EntityType.TNT, Items.TNT),
			Map.entry(EntityType.TNT_MINECART, Items.TNT_MINECART),
			Map.entry(EntityType.TRIDENT, Items.TRIDENT),
			Map.entry(EntityType.VILLAGER, Items.VILLAGER_SPAWN_EGG),
			Map.entry(EntityType.WITHER_SKULL, Items.WITHER_SKELETON_SKULL),
			Map.entry(EntityType.FISHING_BOBBER, Items.FISHING_ROD));

	private EntityIcons() {
	}

	public static ItemStack of(EntityType<?> type) {
		Item item = ICONS.get(type);
		if (item != null) {
			return new ItemStack(item);
		}
		SpawnEggItem egg = SpawnEggItem.byId(type);
		return egg == null ? ItemStack.EMPTY : new ItemStack(egg);
	}
}
