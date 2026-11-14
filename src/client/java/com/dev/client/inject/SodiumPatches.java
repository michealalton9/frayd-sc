package com.dev.client.inject;

import com.dev.client.hook.XrayHooks;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

final class SodiumPatches {
	private SodiumPatches() {
	}

	static List<Patch> all() {
		return List.of(
				Patch.method(ChunkBuilderMeshingTask.class, "execute", ChunkBuildOutput.class, ChunkBuildContext.class, CancellationToken.class)
						.wrap(LevelSlice.class, "getBlockState", BlockState.class, int.class, int.class, int.class)
						.with(XrayHooks.class, "sliceBlock"),
				Patch.method(AbstractBlockRenderContext.class, "shouldDrawSide", boolean.class, Direction.class)
						.wrap(BlockAndTintGetter.class, "getBlockState", BlockState.class, BlockPos.class)
						.with(XrayHooks.class, "neighborState"));
	}
}
