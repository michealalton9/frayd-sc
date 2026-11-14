package com.dev.client.module.render;

import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

final class BiomeIds implements IdMap<Holder<Biome>> {
	private final List<Holder<Biome>> biomes;
	private final Map<ResourceKey<Biome>, Integer> ids = new HashMap<>();

	BiomeIds(List<Holder<Biome>> biomes) {
		this.biomes = List.copyOf(biomes);
		for (int i = 0; i < this.biomes.size(); i++) {
			int id = i;
			this.biomes.get(i).unwrapKey().ifPresent(key -> this.ids.put(key, id));
		}
	}

	@Override
	public int getId(Holder<Biome> biome) {
		return biome.unwrapKey().map(key -> this.ids.getOrDefault(key, -1)).orElse(-1);
	}

	@Override
	public Holder<Biome> byId(int id) {
		return id >= 0 && id < this.biomes.size() ? this.biomes.get(id) : null;
	}

	@Override
	public int size() {
		return this.biomes.size();
	}

	@Override
	public Iterator<Holder<Biome>> iterator() {
		return this.biomes.iterator();
	}
}
