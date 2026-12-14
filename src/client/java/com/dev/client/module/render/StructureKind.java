package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;

public record StructureKind(Identifier id, String name, Item icon, int index) {
	public static final Registry<StructureKind> REGISTRY = build();

	private static Registry<StructureKind> build() {
		MappedRegistry<StructureKind> registry = new MappedRegistry<>(ResourceKey.createRegistryKey(Frayd.id("structure_kind")), Lifecycle.stable());
		List<Object[]> kinds = List.of(
				new Object[]{"ancient_city", "Ancient City", Items.SCULK_SHRIEKER},
				new Object[]{"bastion_remnant", "Bastion Remnant", Items.GILDED_BLACKSTONE},
				new Object[]{"buried_treasure", "Buried Treasure", Items.HEART_OF_THE_SEA},
				new Object[]{"desert_pyramid", "Desert Pyramid", Items.CHISELED_SANDSTONE},
				new Object[]{"end_city", "End City (No Elytra)", Items.PURPUR_BLOCK},
				new Object[]{"fortress", "Nether Fortress", Items.NETHER_BRICKS},
				new Object[]{"igloo", "Igloo", Items.SNOW_BLOCK},
				new Object[]{"jungle_pyramid", "Jungle Temple", Items.MOSSY_COBBLESTONE},
				new Object[]{"mansion", "Woodland Mansion", Items.TOTEM_OF_UNDYING},
				new Object[]{"mineshaft", "Mineshaft", Items.RAIL},
				new Object[]{"mineshaft_mesa", "Mineshaft (Badlands)", Items.POWERED_RAIL},
				new Object[]{"monument", "Ocean Monument", Items.PRISMARINE},
				new Object[]{"nether_fossil", "Nether Fossil", Items.BONE_BLOCK},
				new Object[]{"ocean_ruin_cold", "Ocean Ruin (Cold)", Items.SUSPICIOUS_GRAVEL},
				new Object[]{"ocean_ruin_warm", "Ocean Ruin (Warm)", Items.SUSPICIOUS_SAND},
				new Object[]{"pillager_outpost", "Pillager Outpost", Items.CROSSBOW},
				new Object[]{"ruined_portal", "Ruined Portal", Items.CRYING_OBSIDIAN},
				new Object[]{"ruined_portal_desert", "Ruined Portal (Desert)", Items.CRYING_OBSIDIAN},
				new Object[]{"ruined_portal_jungle", "Ruined Portal (Jungle)", Items.CRYING_OBSIDIAN},
				new Object[]{"ruined_portal_mountain", "Ruined Portal (Mountain)", Items.CRYING_OBSIDIAN},
				new Object[]{"ruined_portal_nether", "Ruined Portal (Nether)", Items.CRYING_OBSIDIAN},
				new Object[]{"ruined_portal_ocean", "Ruined Portal (Ocean)", Items.CRYING_OBSIDIAN},
				new Object[]{"ruined_portal_swamp", "Ruined Portal (Swamp)", Items.CRYING_OBSIDIAN},
				new Object[]{"shipwreck", "Shipwreck", Items.OAK_BOAT},
				new Object[]{"shipwreck_beached", "Shipwreck (Beached)", Items.OAK_BOAT},
				new Object[]{"stronghold", "Stronghold", Items.ENDER_EYE},
				new Object[]{"swamp_hut", "Swamp Hut", Items.CAULDRON},
				new Object[]{"trail_ruins", "Trail Ruins", Items.BRUSH},
				new Object[]{"trial_chambers", "Trial Chambers", Items.TRIAL_KEY},
				new Object[]{"village_desert", "Village (Desert)", Items.BELL},
				new Object[]{"village_plains", "Village (Plains)", Items.BELL},
				new Object[]{"village_savanna", "Village (Savanna)", Items.BELL},
				new Object[]{"village_snowy", "Village (Snowy)", Items.BELL},
				new Object[]{"village_taiga", "Village (Taiga)", Items.BELL},
				new Object[]{"frayd:end_city_ship", "End City (Elytra)", Items.ELYTRA},
				new Object[]{"frayd:end_gateway", "End Gateway", Items.ENDER_PEARL});
		for (int i = 0; i < kinds.size(); i++) {
			Object[] kind = kinds.get(i);
			String name = (String) kind[0];
			Identifier id = name.indexOf(':') >= 0 ? Identifier.parse(name) : Identifier.withDefaultNamespace(name);
			Registry.register(registry, id, new StructureKind(id, (String) kind[1], (Item) kind[2], i));
		}
		return registry.freeze();
	}

	public static final Identifier END_CITY = Identifier.withDefaultNamespace("end_city");
	public static final Identifier END_CITY_SHIP = Frayd.id("end_city_ship");
	public static final Identifier END_GATEWAY = Frayd.id("end_gateway");

	public static StructureKind of(Identifier id) {
		return REGISTRY.getValue(id);
	}

	public static int count() {
		return REGISTRY.size();
	}
}
