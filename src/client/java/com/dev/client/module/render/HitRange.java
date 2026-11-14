package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class HitRange extends Module {
	private static final double VANILLA = 3.0;
	private static final int SEGMENTS = 64;
	private static final double LIFT = 0.02;
	private static final int OUT_OF_RANGE = 0xFFFF5555;
	private static final int IN_RANGE = 0xFF55FF55;

	private final NumberSetting range = register(new NumberSetting("Range", VANILLA, 1, 6, 0.1, " blocks"));
	private final NumberSetting thickness = register(new NumberSetting("Thickness", 2, 0.5, 5, 0.5, ""));
	private final BooleanSetting showInvisible = register(new BooleanSetting("Show Invisible", true));

	public HitRange() {
		super("HitRange", Category.RENDER, "Rings around players that turn green when they're within your reach.");
		this.range.displayAs(blocks -> Math.abs(blocks - VANILLA) < 1.0E-6 ? "Vanilla" : String.format("%.1f blocks", blocks));
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES);
		float width = this.thickness.get().floatValue();
		double reach = reach(mc);
		Vec3 eye = mc.player.getEyePosition(partialTick);

		for (AbstractClientPlayer player : PlayerVisuals.targets(mc, this.showInvisible.get(), true)) {
			AABB box = player.getBoundingBox().move(player.getPosition(partialTick).subtract(player.position()));
			int color = box.distanceToSqr(eye) <= reach * reach ? IN_RANGE : OUT_OF_RANGE;
			double radius = reach + player.getBbWidth() / 2.0;
			Vec3 center = new Vec3((box.minX + box.maxX) / 2.0, box.minY + LIFT, (box.minZ + box.maxZ) / 2.0);
			Vec3 previous = center.add(radius, 0.0, 0.0);
			for (int i = 1; i <= SEGMENTS; i++) {
				double angle = Math.PI * 2.0 * i / SEGMENTS;
				Vec3 next = center.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
				WorldLines.line(lines, pose, camera, previous, next, color, width);
				previous = next;
			}
		}
	}

	private double reach(Minecraft mc) {
		double range = this.range.get();
		return Math.abs(range - VANILLA) < 1.0E-6 ? mc.player.entityInteractionRange() : range;
	}
}
