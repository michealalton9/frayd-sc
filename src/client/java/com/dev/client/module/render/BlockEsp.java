package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.render.ItemLocator.ListMode;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.EspListSetting;
import com.dev.client.setting.EspLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Set;

public class BlockEsp extends Module {
	private static final AABB FULL_BLOCK = new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
	private static final int CROWDED_CHUNK = 2048;

	private final EnumSetting<ListMode> listMode = register(new EnumSetting<>("Mode", ListMode.WHITELIST));
	private final EspListSetting<Block> blocks = register(new EspListSetting<>("Blocks", BuiltInRegistries.BLOCK, block -> block != Blocks.AIR,
			Set.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.ANCIENT_DEBRIS, Blocks.SPAWNER), 0xFFFFFFFF, true));

	private final BlockIndex index = new BlockIndex();
	private ListMode indexedMode;
	private Set<Block> indexedBlocks;

	public BlockEsp() {
		super("BlockESP", Category.RENDER, "Highlights the blocks you pick, through walls, each with its own look.");
		this.blocks.whitelistWhen(() -> this.listMode.get() == ListMode.WHITELIST);
	}

	@Override
	protected void onDisable() {
		this.index.reset();
		this.indexedMode = null;
		this.indexedBlocks = null;
	}

	public void tick(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		Set<Block> active = this.blocks.active();
		boolean filterChanged = this.listMode.get() != this.indexedMode || !active.equals(this.indexedBlocks);
		this.indexedMode = this.listMode.get();
		this.indexedBlocks = active;
		this.index.tick(mc.level, mc.player.position(), mc.options.getEffectiveRenderDistance(), this::matches, filterChanged, this::checkCrowded);
	}

	public void onChunkLoad(ClientLevel level, LevelChunk chunk) {
		if (isEnabled()) {
			this.index.onChunkLoad(level, chunk);
		}
	}

	public void onChunkUnload(ClientLevel level, LevelChunk chunk) {
		if (isEnabled()) {
			this.index.onChunkUnload(level, chunk);
		}
	}

	public void onBlockChanged(ClientLevel level, BlockPos pos, BlockState state) {
		if (isEnabled()) {
			this.index.onBlockChanged(level, pos, state);
		}
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		MultiBufferSource buffers = WorldBuffers.get();
		VertexConsumer quads = buffers.getBuffer(WorldRenderTypes.BLOCK_QUADS);
		VertexConsumer lines = buffers.getBuffer(WorldRenderTypes.BLOCK_LINES);
		VertexConsumer tracers = buffers.getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		TracerStart[] start = new TracerStart[1];
		boolean whitelist = this.listMode.get() == ListMode.WHITELIST;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int playerChunkX = mc.player.chunkPosition().x;
		int playerChunkZ = mc.player.chunkPosition().z;

		this.index.forEach(packed -> {
			pos.set(packed);
			BlockState state = mc.level.getBlockState(pos);
			EspLook look = whitelist ? this.blocks.look(state.getBlock()) : this.blocks.defaultLook();
			int chunkDistance = Math.max(Math.abs((pos.getX() >> 4) - playerChunkX), Math.abs((pos.getZ() >> 4) - playerChunkZ));
			if (chunkDistance > look.searchRadius()) {
				return;
			}
			VoxelShape shape = state.getShape(mc.level, pos);
			AABB box = (shape.isEmpty() ? FULL_BLOCK : shape.bounds()).move(pos);
			if (look.fill()) {
				WorldLines.filledBox(quads, pose, camera, box, look.fillColor());
			}
			if (look.outline()) {
				WorldLines.box(lines, pose, camera, box, look.lineColor(), look.lineWidth());
			}
			if (look.tracer()) {
				if (start[0] == null) {
					start[0] = TracerStart.of(mc, false);
				}
				start[0].line(tracers, box.getCenter(), look.tracerColor(), look.tracerWidth());
			}
		});
	}

	private void checkCrowded(Block block, int count) {
		if (count <= CROWDED_CHUNK) {
			return;
		}
		boolean whitelist = this.listMode.get() == ListMode.WHITELIST;
		EspLook look = whitelist ? this.blocks.look(block) : this.blocks.defaultLook();
		if (!look.antiCrash()) {
			return;
		}
		if (whitelist) {
			this.blocks.setEnabled(block, false);
		} else {
			this.blocks.toggle(block);
		}
		this.index.reset();
		ToggleNotifications.info("BlockESP stopped showing " + block.getName().getString() + ": " + count
				+ " in one chunk (Anti-Crash; likely anti-xray fake ores).");
	}

	private boolean matches(BlockState state) {
		if (state.isAir()) {
			return false;
		}
		boolean listed = this.indexedBlocks != null && this.indexedBlocks.contains(state.getBlock());
		return this.listMode.get() == ListMode.WHITELIST ? listed : !listed;
	}
}
