package com.dev.client.hook;

import com.dev.client.module.render.XrayFilter;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class XrayHooks {
	private static final ThreadLocal<BlockPos.MutableBlockPos> SLICE_POS = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

	private XrayHooks() {
	}

	public static BlockState sectionBlock(RenderSectionRegion region, BlockPos pos) {
		BlockState state = region.getBlockState(pos);
		return XrayFilter.isActive() && !state.isAir() && !XrayFilter.isVisible(state) ? Blocks.AIR.defaultBlockState() : state;
	}

	public static BlockState sliceBlock(BlockAndTintGetter slice, int x, int y, int z) {
		BlockState state = slice.getBlockState(SLICE_POS.get().set(x, y, z));
		return XrayFilter.isActive() && !state.isAir() && !XrayFilter.isVisible(state) ? Blocks.AIR.defaultBlockState() : state;
	}

	public static BlockState neighborState(BlockAndTintGetter level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return XrayFilter.isActive() && !state.isAir() && !XrayFilter.isVisible(state) ? Blocks.AIR.defaultBlockState() : state;
	}

	public static Boolean renderFace(BlockState state, BlockState neighbor, Direction face) {
		return XrayFilter.isActive() && XrayFilter.isVisible(state) && !XrayFilter.isVisible(neighbor) ? Boolean.TRUE : null;
	}

	public static Boolean ambientOcclusion() {
		return XrayFilter.isActive() ? Boolean.FALSE : null;
	}

	public static int light(int original, LevelRenderer.BrightnessGetter getter, BlockAndTintGetter level, BlockState state) {
		return XrayFilter.isActive() ? LightTexture.FULL_BRIGHT : original;
	}
}
