package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class BeaconBeam {
	private static final float SCALE_DISTANCE = 96.0F;
	private static final int GLOW_ALPHA = 32;

	private BeaconBeam() {
	}

	static void draw(Minecraft mc, MultiBufferSource buffers, Vec3 camera, Vec3 bottom, int color, float partialTick) {
		float height = (float) (BeaconRenderer.MAX_RENDER_Y - bottom.y);
		if (height <= 0.0F || mc.level == null || mc.player == null) {
			return;
		}
		float time = Math.floorMod(mc.level.getGameTime(), 40) + partialTick;
		float horizontal = (float) Math.sqrt((bottom.x - camera.x) * (bottom.x - camera.x) + (bottom.z - camera.z) * (bottom.z - camera.z));
		float scale = mc.player.isScoping() ? 1.0F : Math.max(1.0F, horizontal / SCALE_DISTANCE);
		float beamRadius = BeaconRenderer.SOLID_BEAM_RADIUS * scale;
		float glowRadius = BeaconRenderer.BEAM_GLOW_RADIUS * scale;
		float scroll = Mth.frac(-time * 0.2F - Mth.floor(-time * 0.1F));
		float bottomV = -1.0F + scroll;

		Vector3f origin = new Vector3f((float) (bottom.x - camera.x), (float) (bottom.y - camera.y), (float) (bottom.z - camera.z));
		PoseStack.Pose pose = WorldBuffers.pose();

		float angle = (time * 2.25F - 45.0F) * Mth.DEG_TO_RAD;
		float cos = Mth.cos(angle) * beamRadius;
		float sin = Mth.sin(angle) * beamRadius;
		float[] core = {sin, cos, cos, -sin, -cos, sin, -sin, -cos};
		part(pose, buffers.getBuffer(WorldRenderTypes.BEAM), origin, height, ARGB.opaque(color), core,
				height * (0.5F / beamRadius) + bottomV, bottomV);

		float[] glow = {-glowRadius, -glowRadius, glowRadius, -glowRadius, -glowRadius, glowRadius, glowRadius, glowRadius};
		part(pose, buffers.getBuffer(WorldRenderTypes.BEAM_GLOW), origin, height, ARGB.color(GLOW_ALPHA, color), glow,
				height + bottomV, bottomV);
	}

	private static void part(PoseStack.Pose pose, VertexConsumer consumer, Vector3f origin, float height, int color, float[] c, float topV, float bottomV) {
		side(pose, consumer, origin, height, color, c[0], c[1], c[2], c[3], topV, bottomV);
		side(pose, consumer, origin, height, color, c[6], c[7], c[4], c[5], topV, bottomV);
		side(pose, consumer, origin, height, color, c[2], c[3], c[6], c[7], topV, bottomV);
		side(pose, consumer, origin, height, color, c[4], c[5], c[0], c[1], topV, bottomV);
	}

	private static void side(PoseStack.Pose pose, VertexConsumer consumer, Vector3f origin, float height, int color,
			float x1, float z1, float x2, float z2, float topV, float bottomV) {
		vertex(pose, consumer, origin, color, height, x1, z1, 1.0F, topV);
		vertex(pose, consumer, origin, color, 0.0F, x1, z1, 1.0F, bottomV);
		vertex(pose, consumer, origin, color, 0.0F, x2, z2, 0.0F, bottomV);
		vertex(pose, consumer, origin, color, height, x2, z2, 0.0F, topV);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer consumer, Vector3f origin, int color, float y, float x, float z, float u, float v) {
		consumer.addVertex(pose, origin.x + x, origin.y + y, origin.z + z)
				.setColor(color)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightTexture.FULL_BRIGHT)
				.setNormal(pose, 0.0F, 1.0F, 0.0F);
	}
}
