package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public record MapBiome(Identifier id, String name, int color, ResourceKey<Level> dimension, boolean water, int index) {
	public static final Registry<MapBiome> REGISTRY = build();
	private static final List<MapBiome> BY_INDEX = byIndex();

	private static Registry<MapBiome> build() {
		MappedRegistry<MapBiome> registry = new MappedRegistry<>(ResourceKey.createRegistryKey(Frayd.id("map_biome")), Lifecycle.stable());
		Object[][] overworld = {
				{"ocean", 0x1F3F8F, true}, {"deep_ocean", 0x142A66, true}, {"warm_ocean", 0x2A72C6, true},
				{"lukewarm_ocean", 0x2560AE, true}, {"deep_lukewarm_ocean", 0x1C4A8A, true}, {"cold_ocean", 0x2A3F86, true},
				{"deep_cold_ocean", 0x1D2D66, true}, {"frozen_ocean", 0x6F7FC8, true}, {"deep_frozen_ocean", 0x4D5AA0, true},
				{"river", 0x3A6FE0, true}, {"frozen_river", 0x9EB2F0, true},
				{"beach", 0xF0DC8C, false}, {"snowy_beach", 0xF4EED2, false}, {"stony_shore", 0x9A9A88, false},
				{"plains", 0x8DB360, false}, {"sunflower_plains", 0xB5D35A, false}, {"snowy_plains", 0xF0F4F8, false},
				{"ice_spikes", 0xBCE2E8, false}, {"desert", 0xF2C25A, false}, {"swamp", 0x4C7A4A, false},
				{"mangrove_swamp", 0x3E8A66, false}, {"forest", 0x2F7A32, false}, {"flower_forest", 0x5A9A3A, false},
				{"birch_forest", 0x4F9A55, false}, {"old_growth_birch_forest", 0x6AAE6E, false}, {"dark_forest", 0x2E4A1A, false},
				{"pale_garden", 0x9EA294, false}, {"taiga", 0x3A6E5A, false}, {"old_growth_pine_taiga", 0x5A6E52, false},
				{"old_growth_spruce_taiga", 0x6B7A5E, false}, {"snowy_taiga", 0x7FA39A, false}, {"savanna", 0xBDB25F, false},
				{"savanna_plateau", 0xA79D64, false}, {"windswept_savanna", 0xC9BE7A, false}, {"windswept_hills", 0x7A8A74, false},
				{"windswept_gravelly_hills", 0x8E8E8E, false}, {"windswept_forest", 0x4E6E4E, false}, {"jungle", 0x3F8A12, false},
				{"sparse_jungle", 0x6A9A28, false}, {"bamboo_jungle", 0x7AA02A, false}, {"badlands", 0xD9632A, false},
				{"eroded_badlands", 0xE8834A, false}, {"wooded_badlands", 0xB08A5A, false}, {"meadow", 0x83BB6D, false},
				{"cherry_grove", 0xF2A8C4, false}, {"grove", 0x9CC2B2, false}, {"snowy_slopes", 0xDDE4EA, false},
				{"frozen_peaks", 0xB8C4E2, false}, {"jagged_peaks", 0xE8E8F0, false}, {"stony_peaks", 0xA89E92, false},
				{"mushroom_fields", 0xB45CC8, false}, {"dripstone_caves", 0x8A6A4A, false}, {"lush_caves", 0x6AA03A, false},
				{"deep_dark", 0x1C3640, false}};
		Object[][] nether = {
				{"nether_wastes", 0x8E2E2E, false}, {"soul_sand_valley", 0x5E4A3E, false}, {"crimson_forest", 0xB0222A, false},
				{"warped_forest", 0x2A8478, false}, {"basalt_deltas", 0x4A4648, false}};
		Object[][] end = {
				{"the_end", 0xA6A27A, false}, {"end_highlands", 0xC8C49A, false}, {"end_midlands", 0xB2AE84, false},
				{"end_barrens", 0x8E8A66, false}, {"small_end_islands", 0x34324A, false}};
		int index = 0;
		index = add(registry, overworld, Level.OVERWORLD, index);
		index = add(registry, nether, Level.NETHER, index);
		add(registry, end, Level.END, index);
		return registry.freeze();
	}

	private static int add(MappedRegistry<MapBiome> registry, Object[][] biomes, ResourceKey<Level> dimension, int index) {
		for (Object[] biome : biomes) {
			Identifier id = Identifier.withDefaultNamespace((String) biome[0]);
			Registry.register(registry, id, new MapBiome(id, title((String) biome[0]), 0xFF000000 | (int) biome[1], dimension, (boolean) biome[2], index++));
		}
		return index;
	}

	private static List<MapBiome> byIndex() {
		List<MapBiome> list = new ArrayList<>();
		for (MapBiome biome : REGISTRY) {
			list.add(biome);
		}
		list.sort((a, b) -> Integer.compare(a.index(), b.index()));
		return List.copyOf(list);
	}

	private static String title(String path) {
		StringBuilder name = new StringBuilder();
		for (String word : path.split("_")) {
			if (!name.isEmpty()) {
				name.append(' ');
			}
			name.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
		}
		return name.toString();
	}

	public static MapBiome of(Identifier id) {
		return REGISTRY.getValue(id);
	}

	public static MapBiome byIndex(int index) {
		return index >= 0 && index < BY_INDEX.size() ? BY_INDEX.get(index) : null;
	}
}
