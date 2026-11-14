package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;

final class FaceEdges {
	private static final float PIXEL = 1.0F / 16.0F;
	private static final float LIFT = 0.002F;

	private FaceEdges() {
	}

	static void draw(VertexConsumer consumer, PoseStack.Pose pose, double x, double y, double z, Direction face, TextureAtlasSprite sprite) {
		float[] corner = corner(face);
		float[] u = uAxis(face);
		float[] v = vAxis(face);
		float nx = face.getStepX();
		float ny = face.getStepY();
		float nz = face.getStepZ();
		float ox = (float) x + corner[0] + nx * LIFT;
		float oy = (float) y + corner[1] + ny * LIFT;
		float oz = (float) z + corner[2] + nz * LIFT;
		strip(consumer, pose, sprite, ox, oy, oz, u, v, 0.0F, 1.0F, 0.0F, PIXEL, nx, ny, nz);
		strip(consumer, pose, sprite, ox, oy, oz, u, v, 0.0F, 1.0F, 1.0F - PIXEL, 1.0F, nx, ny, nz);
		strip(consumer, pose, sprite, ox, oy, oz, u, v, 0.0F, PIXEL, PIXEL, 1.0F - PIXEL, nx, ny, nz);
		strip(consumer, pose, sprite, ox, oy, oz, u, v, 1.0F - PIXEL, 1.0F, PIXEL, 1.0F - PIXEL, nx, ny, nz);
	}

	private static void strip(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float ox, float oy, float oz,
			float[] u, float[] v, float s0, float s1, float t0, float t1, float nx, float ny, float nz) {
		float[][] points = {{s0, t0}, {s1, t0}, {s1, t1}, {s0, t1}};
		for (int pass = 0; pass < 2; pass++) {
			for (int i = 0; i < 4; i++) {
				float[] point = points[pass == 0 ? i : 3 - i];
				float px = ox + u[0] * point[0] + v[0] * point[1];
				float py = oy + u[1] * point[0] + v[1] * point[1];
				float pz = oz + u[2] * point[0] + v[2] * point[1];
				float texU = sprite.getU0() + (sprite.getU1() - sprite.getU0()) * point[0];
				float texV = sprite.getV0() + (sprite.getV1() - sprite.getV0()) * point[1];
				consumer.addVertex(pose, px, py, pz)
						.setColor(0xFFFFFFFF)
						.setUv(texU, texV)
						.setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(LightTexture.FULL_BRIGHT)
						.setNormal(pose, pass == 0 ? nx : -nx, pass == 0 ? ny : -ny, pass == 0 ? nz : -nz);
			}
		}
	}

	private static float[] corner(Direction face) {
		return switch (face) {
			case DOWN -> new float[]{0.0F, 0.0F, 0.0F};
			case UP -> new float[]{0.0F, 1.0F, 0.0F};
			case NORTH -> new float[]{0.0F, 1.0F, 0.0F};
			case SOUTH -> new float[]{0.0F, 1.0F, 1.0F};
			case WEST -> new float[]{0.0F, 1.0F, 0.0F};
			case EAST -> new float[]{1.0F, 1.0F, 0.0F};
		};
	}

	private static float[] uAxis(Direction face) {
		return face.getAxis() == Direction.Axis.X ? new float[]{0.0F, 0.0F, 1.0F} : new float[]{1.0F, 0.0F, 0.0F};
	}

	private static float[] vAxis(Direction face) {
		return face.getAxis() == Direction.Axis.Y ? new float[]{0.0F, 0.0F, 1.0F} : new float[]{0.0F, -1.0F, 0.0F};
	}
}
