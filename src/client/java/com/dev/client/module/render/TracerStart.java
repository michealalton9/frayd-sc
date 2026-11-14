package com.dev.client.module.render;

import com.dev.client.hook.Access;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

record TracerStart(Vec3 camera, Vec3 origin, Vec3 forward) {
	private static final float ORIGIN_DISTANCE = 1.0F;
	private static final double MIN_DEPTH = 0.1;

	static TracerStart of(Minecraft mc, boolean bottomOfScreen) {
		Camera camera = mc.gameRenderer.getMainCamera();
		GameRenderer renderer = mc.gameRenderer;
		float partialTick = camera.getPartialTickTime();
		Vector3f point = new Vector3f(0.0F, 0.0F, -ORIGIN_DISTANCE);
		if (bottomOfScreen) {
			float fov = Access.getFov(renderer, camera, partialTick, true);
			point.y = -ORIGIN_DISTANCE * (float) Math.tan(Math.toRadians(fov / 2.0F));
		}
		PoseStack bob = new PoseStack();
		Access.bobHurt(renderer, bob, partialTick);
		if (mc.options.bobView().get()) {
			Access.bobView(renderer, bob, partialTick);
		}
		new Matrix4f(bob.last().pose()).invert().transformPosition(point);
		camera.rotation().transform(point);
		return new TracerStart(camera.position(), new Vec3(point), new Vec3(camera.forwardVector()));
	}

	void line(VertexConsumer lines, Vec3 target, int color, float width) {
		Vec3 end = target.subtract(this.camera);
		double originDepth = this.origin.dot(this.forward);
		double endDepth = end.dot(this.forward);
		if (endDepth < MIN_DEPTH) {
			double t = (originDepth - MIN_DEPTH) / (originDepth - endDepth);
			end = this.origin.add(end.subtract(this.origin).scale(t));
		}
		WorldLines.lineRelative(lines, WorldBuffers.pose(), this.origin, end, color, width);
	}
}
