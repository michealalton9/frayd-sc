package com.dev.client.module.render;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class ScreenProjection {
	private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
	private static Vec3 camera = Vec3.ZERO;
	private static float focal = 1.0F;
	private static boolean captured;

	private ScreenProjection() {
	}

	public static void capture(Matrix4f modelView, Matrix4f projection, Vec3 cameraPosition) {
		VIEW_PROJECTION.set(projection).mul(modelView);
		focal = projection.m11();
		camera = cameraPosition;
		captured = true;
	}

	public static Vec3 camera() {
		return camera;
	}

	public static double guiPerBlock(Vec3 world) {
		if (!captured) {
			return 0.0;
		}
		float w = new Vector4f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z), 1.0F)
				.mul(VIEW_PROJECTION).w;
		return w <= 0.0F ? 0.0 : focal * 0.5 * Minecraft.getInstance().getWindow().getGuiScaledHeight() / w;
	}

	public static double[] toGui(Vec3 world) {
		if (!captured) {
			return null;
		}
		Vector4f clip = new Vector4f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z), 1.0F)
				.mul(VIEW_PROJECTION);
		if (clip.w <= 0.0F) {
			return null;
		}
		double ndcX = clip.x / clip.w;
		double ndcY = clip.y / clip.w;
		if (!Double.isFinite(ndcX) || !Double.isFinite(ndcY)) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		return new double[]{
				(ndcX * 0.5 + 0.5) * mc.getWindow().getGuiScaledWidth(),
				(0.5 - ndcY * 0.5) * mc.getWindow().getGuiScaledHeight()
		};
	}
}
