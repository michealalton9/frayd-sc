package com.dev.client.module.render;

import com.dev.client.overlay.OverlayRenderer;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.LinkedHashMap;
import java.util.SequencedMap;

public final class WorldBuffers {
	private static final PoseStack.Pose IDENTITY = new PoseStack().last();
	private static final RenderType[] ORDER = {
			WorldRenderTypes.TEXTURED_BLOCKS, WorldRenderTypes.QUADS, WorldRenderTypes.BEAM, WorldRenderTypes.CHAMS_DEPTH, WorldRenderTypes.LINES,
			WorldRenderTypes.BEAM_GLOW,
			WorldRenderTypes.RAY_HAZE, WorldRenderTypes.RAY_CORE, WorldRenderTypes.RAY_GLOW, WorldRenderTypes.WORLD_UI,
			WorldRenderTypes.BLOCK_QUADS, WorldRenderTypes.BLOCK_LINES, WorldRenderTypes.ENTITY_QUADS, WorldRenderTypes.ENTITY_LINES,
			WorldRenderTypes.CHAMS, WorldRenderTypes.QUADS_SEE_THROUGH, WorldRenderTypes.LINES_SEE_THROUGH
	};

	private static ByteBufferBuilder shared;
	private static SequencedMap<RenderType, ByteBufferBuilder> fixed;
	private static MultiBufferSource.BufferSource buffers;
	private static boolean pending;

	private WorldBuffers() {
	}

	public static MultiBufferSource.BufferSource get() {
		if (buffers == null) {
			shared = new ByteBufferBuilder(4096);
			fixed = new LinkedHashMap<>();
			for (RenderType type : ORDER) {
				fixed.put(type, new ByteBufferBuilder(type.bufferSize()));
			}
			buffers = MultiBufferSource.immediateWithBuffers(fixed, shared);
		}
		pending = true;
		return buffers;
	}

	public static PoseStack.Pose pose() {
		return IDENTITY;
	}

	public static void flush(Minecraft mc) {
		if (!pending) {
			return;
		}
		pending = false;
		if (OverlayRenderer.isActive()) {
			OverlayRenderer.drawWorld(mc, buffers::endBatch);
		} else {
			buffers.endBatch();
		}
	}

	public static void dropStale() {
		if (!pending) {
			return;
		}
		shared.close();
		fixed.values().forEach(ByteBufferBuilder::close);
		buffers = null;
		pending = false;
	}
}
