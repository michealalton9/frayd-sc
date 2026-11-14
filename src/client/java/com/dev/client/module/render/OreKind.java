package com.dev.client.module.render;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.Map;

public enum OreKind {
	COAL("Coal", 0xFF6B6570, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.COAL_ORE),
	IRON("Iron", 0xFFECAD77, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.IRON_ORE),
	GOLD("Gold", 0xFFF7E51E, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE),
	REDSTONE("Redstone", 0xFFF50717, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.REDSTONE_ORE),
	DIAMOND("Diamond", 0xFF21F4FF, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DIAMOND_ORE),
	LAPIS("Lapis", 0xFF2B47FF, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE, Blocks.LAPIS_ORE),
	COPPER("Copper", 0xFFEF9700, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.COPPER_ORE),
	EMERALD("Emerald", 0xFF1BD12D, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE, Blocks.EMERALD_ORE),
	QUARTZ("Quartz", 0xFFCDCDCD, Blocks.NETHER_QUARTZ_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.NETHER_QUARTZ_ORE),
	ANCIENT_DEBRIS("Ancient Debris", 0xFFD11BF5, Blocks.ANCIENT_DEBRIS, Blocks.ANCIENT_DEBRIS, Blocks.ANCIENT_DEBRIS);

	private static final Map<Block, OreKind> BY_BLOCK = new HashMap<>();

	static {
		for (OreKind kind : values()) {
			BY_BLOCK.putIfAbsent(kind.stone, kind);
			BY_BLOCK.putIfAbsent(kind.deepslate, kind);
			BY_BLOCK.putIfAbsent(kind.nether, kind);
		}
		BY_BLOCK.put(Blocks.RAW_IRON_BLOCK, IRON);
		BY_BLOCK.put(Blocks.RAW_COPPER_BLOCK, COPPER);
	}

	private final String label;
	private final int color;
	private final Block stone;
	private final Block deepslate;
	private final Block nether;

	OreKind(String label, int color, Block stone, Block deepslate, Block nether) {
		this.label = label;
		this.color = color;
		this.stone = stone;
		this.deepslate = deepslate;
		this.nether = nether;
	}

	public static OreKind of(Block block) {
		return BY_BLOCK.get(block);
	}

	public String label() {
		return this.label;
	}

	public int color() {
		return this.color;
	}
}
