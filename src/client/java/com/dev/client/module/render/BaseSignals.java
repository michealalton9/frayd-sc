package com.dev.client.module.render;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class BaseSignals {
	private static Map<Block, Signal> signals;
	private static Map<Block, String> paths;

	private BaseSignals() {
	}

	static Signal signal(Block block) {
		return table().get(block);
	}

	static boolean tracked(Block block) {
		return table().containsKey(block) || Structure.SIGNATURE_BLOCKS.contains(block);
	}

	static boolean wood(Block block) {
		String path = path(block);
		return path.endsWith("_planks") || path.endsWith("_log") || path.startsWith("stripped_");
	}

	static boolean builtDeepslate(Block block) {
		String path = path(block);
		return path.contains("deepslate") && !path.equals("deepslate") && !path.endsWith("_ore") && !path.equals("reinforced_deepslate")
				&& !path.equals("infested_deepslate");
	}

	static String path(Block block) {
		table();
		return paths.getOrDefault(block, "");
	}

	static float weight(Block block, ResourceKey<Level> dimension) {
		Signal signal = signal(block);
		if (signal == null) {
			return 0.0F;
		}
		if (dimension == Level.NETHER && (block == Blocks.GLOWSTONE || block == Blocks.SHROOMLIGHT)) {
			return 0.0F;
		}
		if (dimension == Level.END && block == Blocks.END_ROD) {
			return 0.0F;
		}
		if (dimension == Level.NETHER && block == Blocks.NETHER_WART) {
			return 0.0F;
		}
		return signal.weight();
	}

	private static synchronized Map<Block, Signal> table() {
		if (signals != null) {
			return signals;
		}
		Map<Block, Signal> table = new IdentityHashMap<>();
		Map<Block, String> names = new IdentityHashMap<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
			names.put(block, path);
			Signal signal = classify(path);
			if (signal != null) {
				table.put(block, signal);
			}
		}
		paths = names;
		signals = table;
		return table;
	}

	private static Signal classify(String p) {
		switch (p) {
			case "chest", "barrel" -> {
				return new Signal(Category.STORAGE, p.equals("chest") ? 4.0F : 3.0F, 24.0F);
			}
			case "trapped_chest" -> {
				return new Signal(Category.STORAGE, 5.0F, 25.0F);
			}
			case "ender_chest" -> {
				return new Signal(Category.STORAGE, 3.0F, 12.0F);
			}
			case "hopper", "crafter" -> {
				return new Signal(Category.STORAGE, p.equals("hopper") ? 2.0F : 3.0F, 12.0F);
			}
			case "dropper", "dispenser" -> {
				return new Signal(Category.STORAGE, 1.0F, 6.0F);
			}
			case "chiseled_bookshelf" -> {
				return new Signal(Category.STORAGE, 2.0F, 8.0F);
			}
			case "decorated_pot" -> {
				return new Signal(Category.DECOR, 0.5F, 3.0F);
			}
			case "crafting_table", "furnace", "smoker", "blast_furnace" -> {
				return new Signal(Category.UTILITY, 2.0F, 10.0F);
			}
			case "brewing_stand", "anvil", "chipped_anvil", "damaged_anvil" -> {
				return new Signal(Category.UTILITY, 3.0F, 12.0F);
			}
			case "enchanting_table", "beehive", "lodestone", "conduit" -> {
				return new Signal(Category.UTILITY, 4.0F, 12.0F);
			}
			case "respawn_anchor" -> {
				return new Signal(Category.UTILITY, 5.0F, 15.0F);
			}
			case "beacon" -> {
				return new Signal(Category.VALUABLE, 10.0F, 30.0F);
			}
			case "cartography_table", "fletching_table", "loom", "grindstone", "stonecutter", "lectern", "cauldron", "water_cauldron",
					"lava_cauldron", "powder_snow_cauldron", "note_block" -> {
				return new Signal(Category.UTILITY, 1.0F, 6.0F);
			}
			case "smithing_table" -> {
				return new Signal(Category.UTILITY, 1.5F, 6.0F);
			}
			case "composter", "bookshelf" -> {
				return new Signal(Category.UTILITY, 0.5F, 4.0F);
			}
			case "jukebox" -> {
				return new Signal(Category.UTILITY, 2.0F, 6.0F);
			}
			case "torch", "wall_torch", "soul_torch", "soul_wall_torch", "copper_torch", "copper_wall_torch", "campfire", "soul_campfire",
					"sea_lantern", "end_rod" -> {
				return new Signal(Category.LIGHT, 1.0F, 8.0F);
			}
			case "glowstone", "redstone_lamp", "jack_o_lantern", "shroomlight" -> {
				return new Signal(Category.LIGHT, 2.0F, 10.0F);
			}
			case "repeater", "piston", "lever", "tripwire_hook" -> {
				return new Signal(Category.REDSTONE, p.equals("repeater") || p.equals("piston") ? 1.0F : 0.5F, 8.0F);
			}
			case "comparator", "sticky_piston", "observer", "daylight_detector", "target", "powered_rail", "detector_rail", "activator_rail" -> {
				return new Signal(Category.REDSTONE, 1.5F, 10.0F);
			}
			case "redstone_wire" -> {
				return new Signal(Category.REDSTONE, 0.2F, 6.0F);
			}
			case "redstone_torch", "redstone_wall_torch" -> {
				return new Signal(Category.REDSTONE, 0.5F, 4.0F);
			}
			case "slime_block", "honey_block", "tnt" -> {
				return new Signal(Category.REDSTONE, 2.0F, 10.0F);
			}
			case "diamond_block", "emerald_block" -> {
				return new Signal(Category.VALUABLE, 5.0F, 20.0F);
			}
			case "netherite_block" -> {
				return new Signal(Category.VALUABLE, 8.0F, 24.0F);
			}
			case "iron_block", "lapis_block", "redstone_block" -> {
				return new Signal(Category.VALUABLE, 1.5F, 10.0F);
			}
			case "gold_block", "coal_block" -> {
				return new Signal(Category.VALUABLE, 0.5F, 4.0F);
			}
			case "farmland" -> {
				return new Signal(Category.FARM, 0.4F, 6.0F);
			}
			case "wheat", "carrots", "potatoes", "beetroots", "melon_stem", "pumpkin_stem", "attached_melon_stem", "attached_pumpkin_stem",
					"nether_wart", "torchflower_crop", "pitcher_crop" -> {
				return new Signal(Category.FARM, 0.2F, 4.0F);
			}
			case "cake", "scaffolding" -> {
				return new Signal(Category.DECOR, p.equals("cake") ? 3.0F : 1.0F, 6.0F);
			}
			case "flower_pot", "ladder" -> {
				return new Signal(Category.DECOR, p.equals("ladder") ? 0.2F : 0.5F, 3.0F);
			}
			case "glass", "glass_pane", "iron_bars", "iron_chain", "chain", "hay_block", "smooth_stone", "tinted_glass" -> {
				return new Signal(Category.BUILD, p.equals("tinted_glass") ? 0.5F : p.equals("hay_block") || p.equals("smooth_stone") ? 0.2F : 0.1F, 5.0F);
			}
			default -> {
			}
		}
		if (p.endsWith("shulker_box")) {
			return new Signal(Category.STORAGE, 8.0F, 32.0F);
		}
		if (p.endsWith("copper_chest")) {
			return new Signal(Category.STORAGE, 3.0F, 15.0F);
		}
		if (p.endsWith("_bed")) {
			return new Signal(Category.BED, 2.0F, 12.0F);
		}
		if (p.endsWith("copper_lantern") || p.equals("lantern") || p.equals("soul_lantern")) {
			return new Signal(Category.LIGHT, 1.5F, 9.0F);
		}
		if (p.endsWith("froglight")) {
			return new Signal(Category.LIGHT, 2.0F, 10.0F);
		}
		if (p.endsWith("copper_bulb")) {
			return new Signal(Category.LIGHT, 1.5F, 8.0F);
		}
		if (p.endsWith("candle")) {
			return new Signal(Category.LIGHT, 0.5F, 4.0F);
		}
		if (p.endsWith("candle_cake")) {
			return new Signal(Category.DECOR, 3.0F, 6.0F);
		}
		if (p.endsWith("_button") || p.endsWith("_pressure_plate")) {
			return new Signal(Category.REDSTONE, 0.3F, 3.0F);
		}
		if (p.endsWith("_sign")) {
			return new Signal(Category.DECOR, 1.5F, 9.0F);
		}
		if (p.endsWith("_banner")) {
			return new Signal(Category.DECOR, 2.0F, 10.0F);
		}
		if ((p.endsWith("_head") || p.endsWith("_skull")) && !p.equals("piston_head")) {
			return new Signal(Category.DECOR, 2.0F, 8.0F);
		}
		if (p.startsWith("potted_")) {
			return new Signal(Category.DECOR, 0.5F, 3.0F);
		}
		if (p.endsWith("_carpet")) {
			return new Signal(Category.DECOR, 0.2F, 3.0F);
		}
		if (p.endsWith("_concrete")) {
			return new Signal(Category.BUILD, 0.4F, 6.0F);
		}
		if (p.endsWith("_concrete_powder")) {
			return new Signal(Category.BUILD, 0.3F, 5.0F);
		}
		if (p.endsWith("_glazed_terracotta")) {
			return new Signal(Category.BUILD, 0.5F, 6.0F);
		}
		if (p.endsWith("stained_glass")) {
			return new Signal(Category.BUILD, 0.3F, 5.0F);
		}
		if (p.endsWith("stained_glass_pane")) {
			return new Signal(Category.BUILD, 0.2F, 4.0F);
		}
		if (p.endsWith("_wool")) {
			return new Signal(Category.BUILD, 0.3F, 5.0F);
		}
		if (p.contains("quartz") && !p.contains("ore")) {
			return new Signal(Category.BUILD, 0.4F, 6.0F);
		}
		if (p.endsWith("_door")) {
			return new Signal(Category.BUILD, 0.4F, 4.0F);
		}
		if (p.endsWith("_trapdoor") || p.endsWith("_fence_gate")) {
			return new Signal(Category.BUILD, 0.25F, 4.0F);
		}
		if (p.startsWith("polished_") || p.endsWith("bricks") || p.endsWith("_slab") || p.endsWith("_stairs") || p.startsWith("stripped_")) {
			return new Signal(Category.BUILD, 0.1F, 4.0F);
		}
		return null;
	}

	static Set<Structure> signatures(Object2IntMap<Block> counts, Object2IntMap<String> extra) {
		Set<Structure> found = EnumSet.noneOf(Structure.class);
		for (Structure structure : Structure.values()) {
			if (structure.detect.test(new Counts(counts, extra))) {
				found.add(structure);
			}
		}
		return found;
	}

	static boolean inPalette(Set<Structure> structures, Block block) {
		if (structures.isEmpty()) {
			return false;
		}
		String path = path(block);
		for (Structure structure : structures) {
			if (structure.palette.test(path)) {
				return true;
			}
		}
		return false;
	}

	enum Category {
		STORAGE("storage"),
		UTILITY("workstations"),
		BED("beds"),
		LIGHT("lights"),
		REDSTONE("redstone"),
		VALUABLE("valuable blocks"),
		DECOR("signs, banners and decor"),
		BUILD("player-made blocks"),
		FARM("farm blocks");

		final String label;

		Category(String label) {
			this.label = label;
		}
	}

	record Signal(Category category, float weight, float cap) {
	}

	record Counts(Object2IntMap<Block> blocks, Object2IntMap<String> extra) {
		int of(Block block) {
			return this.blocks.getInt(block);
		}

		int extra(String key) {
			return this.extra.getInt(key);
		}

		int sum(Block... blocks) {
			int total = 0;
			for (Block block : blocks) {
				total += of(block);
			}
			return total;
		}
	}

	enum Structure {
		VILLAGE("a village",
				c -> c.of(Blocks.BELL) > 0 || c.of(Blocks.DIRT_PATH) >= 12 && c.sum(Blocks.COMPOSTER, Blocks.LECTERN, Blocks.SMITHING_TABLE,
						Blocks.FLETCHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.LOOM, Blocks.HAY_BLOCK, Blocks.BARREL) > 0,
				p -> p.endsWith("_bed") || p.equals("chest") || p.equals("barrel") || p.equals("crafting_table") || p.equals("furnace")
						|| p.equals("smoker") || p.equals("blast_furnace") || p.equals("lectern") || p.equals("composter")
						|| p.equals("cartography_table") || p.equals("fletching_table") || p.equals("smithing_table") || p.equals("loom")
						|| p.equals("grindstone") || p.equals("stonecutter") || p.equals("brewing_stand") || p.contains("cauldron")
						|| p.equals("torch") || p.equals("wall_torch") || p.equals("lantern") || p.equals("campfire") || p.equals("bell")
						|| p.contains("glass") || p.equals("hay_block") || p.endsWith("_wool") || p.endsWith("_carpet") || p.startsWith("potted_")
						|| p.equals("flower_pot") || p.endsWith("_door") || p.endsWith("_trapdoor") || p.equals("ladder") || p.equals("bookshelf")
						|| p.endsWith("_stairs") || p.endsWith("_slab") || p.startsWith("stripped_") || p.endsWith("_fence_gate")
						|| p.endsWith("_bricks") || p.equals("smooth_stone") || p.endsWith("_pressure_plate") || p.endsWith("_banner")
						|| p.equals("iron_bars") || p.endsWith("_terracotta") || p.equals("emerald_block") || p.equals("jack_o_lantern")
						|| p.equals("iron_block") || p.equals("note_block") || p.equals("anvil") || p.equals("farmland") || p.equals("wheat")
						|| p.equals("carrots") || p.equals("potatoes") || p.equals("beetroots") || p.contains("melon") || p.contains("pumpkin")),
		MINESHAFT("a mineshaft",
				c -> c.of(Blocks.COBWEB) >= 4 && c.of(Blocks.RAIL) >= 2 || c.extra("spawner:cave_spider") > 0,
				p -> p.equals("rail") || p.equals("torch") || p.equals("wall_torch")),
		STRONGHOLD("a stronghold",
				c -> c.of(Blocks.END_PORTAL_FRAME) > 0 || c.sum(Blocks.INFESTED_STONE_BRICKS, Blocks.INFESTED_MOSSY_STONE_BRICKS,
						Blocks.INFESTED_CRACKED_STONE_BRICKS) > 0 || c.extra("spawner:silverfish") > 0
						|| c.sum(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS) >= 60 && c.of(Blocks.IRON_BARS) > 0,
				p -> p.contains("stone_brick") || p.equals("iron_bars") || p.equals("iron_door") || p.equals("torch") || p.equals("wall_torch")
						|| p.equals("bookshelf") || p.equals("ladder") || p.equals("chest") || p.endsWith("_door") || p.endsWith("_button")
						|| p.equals("smooth_stone_slab") || p.endsWith("_slab") || p.endsWith("_stairs") || p.endsWith("_planks")
						|| p.endsWith("_fence") || p.equals("cobweb") || p.equals("end_portal_frame") || p.equals("polished_andesite")),
		DUNGEON("a dungeon",
				c -> c.of(Blocks.MOSSY_COBBLESTONE) >= 4 && c.extra("spawners") > 0,
				p -> p.equals("chest")),
		TRIAL_CHAMBER("a trial chamber",
				c -> c.of(Blocks.TRIAL_SPAWNER) > 0 || c.of(Blocks.VAULT) > 0 || c.of(Blocks.TUFF_BRICKS) >= 30,
				p -> p.contains("copper") || p.contains("tuff") || p.equals("chest") || p.equals("barrel") || p.equals("decorated_pot")
						|| p.equals("dispenser") || p.equals("hay_block") || p.endsWith("_wool") || p.endsWith("_carpet") || p.equals("lantern")
						|| p.contains("glass") || p.endsWith("_bed") || p.equals("crafting_table") || p.contains("bricks") || p.equals("ladder")
						|| p.endsWith("_door") || p.endsWith("_trapdoor") || p.contains("pressure_plate") || p.contains("candle")
						|| p.equals("redstone_block") || p.equals("redstone_wire") || p.equals("lever") || p.startsWith("polished_")
						|| p.endsWith("_slab") || p.endsWith("_stairs") || p.startsWith("stripped_") || p.equals("cobweb")),
		ANCIENT_CITY("an ancient city",
				c -> c.of(Blocks.REINFORCED_DEEPSLATE) > 0 || c.of(Blocks.SCULK_SHRIEKER) > 0
						|| c.of(Blocks.DEEPSLATE_TILES) >= 40 && c.sum(Blocks.SCULK, Blocks.SCULK_VEIN, Blocks.SCULK_SENSOR) >= 10,
				p -> p.contains("deepslate") || p.contains("sculk") || p.contains("candle") || p.contains("soul") || p.equals("chest")
						|| p.endsWith("_wool") || p.endsWith("_carpet") || p.endsWith("_skull") || p.equals("redstone_lamp")
						|| p.contains("dark_oak") || p.contains("basalt") || p.equals("lever") || p.equals("redstone_wire")
						|| p.equals("iron_chain") || p.equals("chain") || p.contains("ice") || p.equals("comparator") || p.equals("repeater")
						|| p.contains("glass") || p.endsWith("_slab") || p.endsWith("_stairs") || p.equals("ladder") || p.contains("pressure_plate")),
		IGLOO("an igloo",
				c -> c.of(Blocks.SNOW_BLOCK) >= 20 && (c.of(Blocks.WHITE_CARPET) > 0 || c.of(Blocks.REDSTONE_TORCH) > 0 || c.of(Blocks.RED_BED) > 0),
				p -> p.equals("white_carpet") || p.equals("furnace") || p.equals("crafting_table") || p.equals("red_bed") || p.contains("torch")
						|| p.equals("chest") || p.equals("brewing_stand") || p.equals("cauldron") || p.contains("stone_brick") || p.equals("ladder")
						|| p.endsWith("_trapdoor") || p.equals("iron_bars") || p.endsWith("_sign") || p.equals("light_gray_carpet")
						|| p.equals("polished_andesite") || p.equals("redstone_wire") || p.equals("lever") || p.equals("sticky_piston")
						|| p.equals("observer") || p.equals("repeater") || p.equals("comparator") || p.endsWith("_button")),
		SHIPWRECK("a shipwreck",
				c -> c.extra("waterlogged_chests") > 0 && c.extra("wood") >= 30,
				p -> p.equals("chest") || p.endsWith("_trapdoor") || p.endsWith("_door") || p.startsWith("stripped_") || p.endsWith("_slab")
						|| p.endsWith("_stairs")),
		MONUMENT("an ocean monument",
				c -> c.sum(Blocks.PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE) >= 30,
				p -> p.equals("sea_lantern") || p.equals("gold_block") || p.contains("prismarine")),
		RUINED_PORTAL("a ruined portal",
				c -> c.of(Blocks.CRYING_OBSIDIAN) > 0 || c.of(Blocks.OBSIDIAN) > 0 && c.of(Blocks.NETHERRACK) > 0 && c.of(Blocks.MAGMA_BLOCK) > 0,
				p -> p.equals("gold_block") || p.equals("chest") || p.equals("iron_bars") || p.contains("stone_brick") || p.endsWith("_slab")
						|| p.endsWith("_stairs") || p.contains("blackstone")),
		DESERT_PYRAMID("a desert pyramid",
				c -> c.of(Blocks.CHISELED_SANDSTONE) > 0 && c.of(Blocks.ORANGE_TERRACOTTA) > 0,
				p -> p.equals("tnt") || p.equals("chest") || p.contains("pressure_plate") || p.contains("terracotta")),
		JUNGLE_TEMPLE("a jungle temple",
				c -> c.of(Blocks.TRIPWIRE_HOOK) >= 2 && c.of(Blocks.MOSSY_COBBLESTONE) > 0 || c.of(Blocks.CHISELED_STONE_BRICKS) > 0
						&& c.of(Blocks.MOSSY_COBBLESTONE) >= 10,
				p -> p.equals("chest") || p.equals("dispenser") || p.contains("piston") || p.equals("redstone_wire") || p.equals("repeater")
						|| p.equals("lever") || p.equals("tripwire_hook") || p.equals("observer") || p.contains("stone_brick") || p.endsWith("_stairs")),
		WITCH_HUT("a witch hut",
				c -> c.of(Blocks.CAULDRON) > 0 && c.of(Blocks.POTTED_RED_MUSHROOM) > 0,
				p -> p.contains("cauldron") || p.startsWith("potted_") || p.equals("crafting_table") || p.endsWith("_stairs") || p.endsWith("_slab")),
		OUTPOST("a pillager outpost",
				c -> c.of(Blocks.BIRCH_PLANKS) >= 20 && c.of(Blocks.DARK_OAK_LOG) >= 8,
				p -> p.endsWith("_banner") || p.equals("chest") || p.equals("torch") || p.equals("wall_torch") || p.equals("carved_pumpkin")
						|| p.equals("hay_block") || p.equals("target") || p.endsWith("_slab") || p.endsWith("_stairs") || p.equals("crafting_table")),
		MANSION("a woodland mansion",
				c -> c.of(Blocks.DARK_OAK_PLANKS) >= 150 && c.of(Blocks.BIRCH_PLANKS) >= 10,
				p -> true),
		TRAIL_RUINS("trail ruins",
				c -> c.sum(Blocks.SUSPICIOUS_GRAVEL, Blocks.SUSPICIOUS_SAND) > 0 || c.sum(Blocks.MUD_BRICKS, Blocks.PACKED_MUD) >= 30,
				p -> p.contains("terracotta") || p.contains("candle") || p.contains("brick") || p.contains("glass") || p.equals("decorated_pot")
						|| p.equals("chest") || p.endsWith("_slab") || p.endsWith("_stairs") || p.equals("lantern") || p.endsWith("_wool")),
		FORTRESS("a nether fortress",
				c -> c.of(Blocks.NETHER_BRICKS) >= 40,
				p -> p.contains("nether_brick") || p.equals("chest")),
		BASTION("a bastion",
				c -> c.of(Blocks.POLISHED_BLACKSTONE_BRICKS) >= 40 || c.of(Blocks.GILDED_BLACKSTONE) > 0,
				p -> p.contains("blackstone") || p.equals("gold_block") || p.equals("chest") || p.contains("chain") || p.contains("lantern")
						|| p.contains("basalt") || p.endsWith("_slab") || p.endsWith("_stairs")),
		END_CITY("an end city",
				c -> c.of(Blocks.PURPUR_BLOCK) >= 30 || c.of(Blocks.PURPUR_PILLAR) >= 10,
				p -> p.contains("purpur") || p.equals("end_rod") || p.contains("end_stone_brick") || p.equals("chest") || p.equals("brewing_stand")
						|| p.endsWith("_banner") || p.contains("glass") || p.equals("dragon_head") || p.equals("dragon_wall_head") || p.equals("ladder"));

		static final Set<Block> SIGNATURE_BLOCKS = Set.of(Blocks.BELL, Blocks.DIRT_PATH, Blocks.COBWEB, Blocks.RAIL, Blocks.END_PORTAL_FRAME,
				Blocks.INFESTED_STONE_BRICKS, Blocks.INFESTED_MOSSY_STONE_BRICKS, Blocks.INFESTED_CRACKED_STONE_BRICKS, Blocks.STONE_BRICKS,
				Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.TRIAL_SPAWNER,
				Blocks.VAULT, Blocks.TUFF_BRICKS, Blocks.REINFORCED_DEEPSLATE, Blocks.SCULK_SHRIEKER, Blocks.DEEPSLATE_TILES, Blocks.SCULK,
				Blocks.SCULK_VEIN, Blocks.SCULK_SENSOR, Blocks.SNOW_BLOCK, Blocks.PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE,
				Blocks.CRYING_OBSIDIAN, Blocks.OBSIDIAN, Blocks.NETHERRACK, Blocks.MAGMA_BLOCK, Blocks.CHISELED_SANDSTONE, Blocks.ORANGE_TERRACOTTA,
				Blocks.POTTED_RED_MUSHROOM, Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.SUSPICIOUS_GRAVEL,
				Blocks.SUSPICIOUS_SAND, Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.NETHER_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS,
				Blocks.GILDED_BLACKSTONE, Blocks.PURPUR_BLOCK, Blocks.PURPUR_PILLAR, Blocks.WHITE_CARPET, Blocks.REDSTONE_TORCH, Blocks.RED_BED,
				Blocks.CAULDRON, Blocks.TRIPWIRE_HOOK, Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.COMPOSTER, Blocks.LECTERN, Blocks.SMITHING_TABLE,
				Blocks.FLETCHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.LOOM, Blocks.IRON_BARS);

		final String label;
		private final Predicate<Counts> detect;
		private final Predicate<String> palette;

		Structure(String label, Predicate<Counts> detect, Predicate<String> palette) {
			this.label = label;
			this.detect = detect;
			this.palette = palette;
		}
	}
}
