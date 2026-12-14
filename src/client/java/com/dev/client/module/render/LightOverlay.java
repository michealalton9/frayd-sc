package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class LightOverlay extends Module {
	private static final int REFRESH_TICKS = 10;
	private static final double INSET = 0.2;
	private static final double LIFT = 0.02;

	private final NumberSetting lightLevel = register(new NumberSetting("Light Level", 1, 0, 15, 1, ""));
	private final NumberSetting range = register(new NumberSetting("Range", 16, 4, 32, 1, " blocks"));
	private final BooleanSetting showSafe = register(new BooleanSetting("Show Safe", true));
	private final ColorSetting safeColor = register(new ColorSetting("Safe Color", 0xFF55FF55));
	private final ColorSetting spawnColor = register(new ColorSetting("Spawn Color", 0xFFFF5555));
	private final NumberSetting thickness = register(new NumberSetting("Thickness", 2, 0.5, 5, 0.5, ""));

	private final LongArrayList safe = new LongArrayList();
	private final LongArrayList spawnable = new LongArrayList();
	private int cooldown;

	public LightOverlay() {
		super("Light Overlay", Category.RENDER, "Marks where monsters can spawn: a red X where they can, a green X where it's lit enough that they can't.");
		this.safeColor.visibleWhen(this.showSafe::get);
	}

	@Override
	protected void onDisable() {
		this.safe.clear();
		this.spawnable.clear();
		this.cooldown = 0;
	}

	public void tick(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null || --this.cooldown > 0) {
			return;
		}
		this.cooldown = REFRESH_TICKS;
		this.safe.clear();
		this.spawnable.clear();
		ClientLevel level = mc.level;
		BlockPos center = mc.player.blockPosition();
		int radius = this.range.get().intValue();
		int vertical = Math.max(4, radius / 2);
		int threshold = this.lightLevel.get().intValue();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				if (x * x + z * z > radius * radius) {
					continue;
				}
				for (int y = -vertical; y <= vertical; y++) {
					pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
					if (!canSpawnAt(level, pos)) {
						continue;
					}
					boolean lit = level.getBrightness(LightLayer.BLOCK, pos) >= threshold;
					(lit ? this.safe : this.spawnable).add(pos.asLong());
				}
			}
		}
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || (this.safe.isEmpty() && this.spawnable.isEmpty())) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES);
		float width = this.thickness.get().floatValue();
		if (this.showSafe.get()) {
			drawCrosses(lines, pose, camera, this.safe, this.safeColor.get(), width);
		}
		drawCrosses(lines, pose, camera, this.spawnable, this.spawnColor.get(), width);
	}

	private static void drawCrosses(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, LongArrayList positions, int color, float width) {
		for (int i = 0; i < positions.size(); i++) {
			long packed = positions.getLong(i);
			double x = BlockPos.getX(packed);
			double y = BlockPos.getY(packed) + LIFT;
			double z = BlockPos.getZ(packed);
			WorldLines.line(lines, pose, camera, new Vec3(x + INSET, y, z + INSET), new Vec3(x + 1 - INSET, y, z + 1 - INSET), color, width);
			WorldLines.line(lines, pose, camera, new Vec3(x + 1 - INSET, y, z + INSET), new Vec3(x + INSET, y, z + 1 - INSET), color, width);
		}
	}

	private static boolean canSpawnAt(ClientLevel level, BlockPos.MutableBlockPos pos) {
		BlockState at = level.getBlockState(pos);
		if (!NaturalSpawner.isValidEmptySpawnBlock(level, pos, at, at.getFluidState(), EntityType.ZOMBIE)) {
			return false;
		}
		BlockPos above = pos.above();
		BlockState aboveState = level.getBlockState(above);
		if (!NaturalSpawner.isValidEmptySpawnBlock(level, above, aboveState, aboveState.getFluidState(), EntityType.ZOMBIE)) {
			return false;
		}
		BlockPos below = pos.below();
		return level.getBlockState(below).isValidSpawn(level, below, EntityType.ZOMBIE);
	}
}
