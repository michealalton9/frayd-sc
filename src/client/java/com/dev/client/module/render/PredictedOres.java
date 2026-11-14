package com.dev.client.module.render;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.List;

record PredictedOres(long[] positions, BlockState[] states, OreKind[] kinds) {
	static PredictedOres scan(ChunkAccess chunk) {
		ChunkPos pos = chunk.getPos();
		LongArrayList positions = new LongArrayList();
		List<BlockState> states = new ArrayList<>();
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(PredictedOres::isOre)) {
				continue;
			}
			int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						if (isOre(state)) {
							positions.add(BlockPos.asLong(pos.getMinBlockX() + x, baseY + y, pos.getMinBlockZ() + z));
							states.add(state);
						}
					}
				}
			}
		}
		return of(positions, states);
	}

	static PredictedOres merge(List<PredictedOres> parts) {
		LongSet seen = new LongOpenHashSet();
		LongArrayList positions = new LongArrayList();
		List<BlockState> states = new ArrayList<>();
		for (PredictedOres part : parts) {
			for (int i = 0; i < part.positions.length; i++) {
				if (seen.add(part.positions[i])) {
					positions.add(part.positions[i]);
					states.add(part.states[i]);
				}
			}
		}
		return of(positions, states);
	}

	private static PredictedOres of(LongArrayList positions, List<BlockState> states) {
		BlockState[] stateArray = states.toArray(BlockState[]::new);
		OreKind[] kinds = new OreKind[stateArray.length];
		for (int i = 0; i < stateArray.length; i++) {
			kinds[i] = OreKind.of(stateArray[i].getBlock());
		}
		return new PredictedOres(positions.toLongArray(), stateArray, kinds);
	}

	private static boolean isOre(BlockState state) {
		return OreKind.of(state.getBlock()) != null;
	}
}
