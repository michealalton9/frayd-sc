package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class LogOutEsp extends Module {
	private static final int FILL_ALPHA = 0x40;
	private static final float LINE_WIDTH = 2.0F;
	private static final float TRACER_WIDTH = 1.5F;

	private final ColorSetting color = register(new ColorSetting("Color", 0xFFFF5555).opaque());
	private final BooleanSetting tracer = register(new BooleanSetting("Tracer", true));

	private final Set<UUID> combat = new HashSet<>();
	private final Map<UUID, Spot> spots = new HashMap<>();

	public LogOutEsp() {
		super("LogoutESP", Category.RENDER, "Marks where a player you were fighting logged out or left your render distance.");
	}

	public void onDamage(ClientboundDamageEventPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return;
		}
		Entity target = mc.level.getEntity(packet.entityId());
		Entity cause = packet.getSource(mc.level).getEntity();
		if (target == mc.player && cause instanceof Player other && other != mc.player) {
			this.combat.add(other.getUUID());
		} else if (cause == mc.player && target instanceof Player other && other != mc.player) {
			this.combat.add(other.getUUID());
		}
	}

	public void onUnload(Entity entity, ClientLevel level) {
		Minecraft mc = Minecraft.getInstance();
		if (!(entity instanceof Player player) || mc.player == null || player == mc.player || level != mc.level
				|| !this.combat.contains(player.getUUID()) || player.isDeadOrDying()) {
			return;
		}
		this.spots.put(player.getUUID(), new Spot(level.dimension(), player.blockPosition()));
	}

	public void onLoad(Entity entity) {
		if (entity instanceof Player player) {
			this.spots.remove(player.getUUID());
		}
	}

	public void reset() {
		this.combat.clear();
		this.spots.clear();
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null || this.spots.isEmpty()) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		MultiBufferSource buffers = WorldBuffers.get();
		VertexConsumer quads = buffers.getBuffer(WorldRenderTypes.QUADS_SEE_THROUGH);
		VertexConsumer lines = buffers.getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		TracerStart start = this.tracer.get() ? TracerStart.of(mc, false) : null;
		int color = this.color.get();
		int fill = (FILL_ALPHA << 24) | (color & 0xFFFFFF);
		for (Spot spot : this.spots.values()) {
			if (spot.dimension() != mc.level.dimension()) {
				continue;
			}
			BlockPos feet = spot.feet();
			AABB box = new AABB(feet.getX(), feet.getY(), feet.getZ(), feet.getX() + 1.0, feet.getY() + 2.0, feet.getZ() + 1.0);
			WorldLines.filledBox(quads, pose, camera, box, fill);
			WorldLines.box(lines, pose, camera, box, color, LINE_WIDTH);
			if (start != null) {
				start.line(lines, box.getCenter(), color, TRACER_WIDTH);
			}
		}
	}

	private record Spot(ResourceKey<Level> dimension, BlockPos feet) {
	}
}
