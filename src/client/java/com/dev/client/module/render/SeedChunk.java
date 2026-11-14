package com.dev.client.module.render;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.ticks.ProtoChunkTicks;

import java.util.EnumSet;
import java.util.Map;

final class SeedChunk extends ProtoChunk {
	private final LevelHeightAccessor heights;
	private final PalettedContainerFactory containers;

	SeedChunk(ChunkPos pos, LevelHeightAccessor heights, PalettedContainerFactory containers) {
		super(pos, UpgradeData.EMPTY, heights, containers, null);
		this.heights = heights;
		this.containers = containers;
	}

	private SeedChunk(ChunkPos pos, LevelChunkSection[] sections, LevelHeightAccessor heights, PalettedContainerFactory containers) {
		super(pos, UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), heights, containers, null);
		this.heights = heights;
		this.containers = containers;
	}

	void finish() {
		this.noiseChunk = null;
		Heightmap.primeHeightmaps(this, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE));
	}

	SeedChunk copy() {
		LevelChunkSection[] source = getSections();
		LevelChunkSection[] sections = new LevelChunkSection[source.length];
		for (int i = 0; i < source.length; i++) {
			sections[i] = source[i].copy();
		}
		SeedChunk copy = new SeedChunk(getPos(), sections, this.heights, this.containers);
		for (Map.Entry<Heightmap.Types, Heightmap> entry : getHeightmaps()) {
			copy.setHeightmap(entry.getKey(), entry.getValue().getRawData().clone());
		}
		copy.setPersistedStatus(ChunkStatus.CARVERS);
		return copy;
	}
}
