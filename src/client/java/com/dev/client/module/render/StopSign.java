package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class StopSign {
	private static final Identifier TEXTURE = Frayd.id("textures/kill_effect/stop.png");
	private static final float SIZE = 0.28F;
	private static final float FORWARD = 0.35F;

	private StopSign() {
	}

	static void submit(PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector, Vec3 torso) {
		Vec3 cameraPos = camera.pos;
		Vec3 toCamera = cameraPos.subtract(torso);
		double distance = toCamera.length();
		if (distance < 1.0E-3) {
			return;
		}
		Vec3 center = torso.add(toCamera.scale(Math.min(FORWARD, distance * 0.5) / distance)).subtract(cameraPos);
		Quaternionf rotation = camera.orientation;
		collector.submitCustomGeometry(poseStack, RenderTypes.text(TEXTURE), (pose, consumer) -> {
			float[][] corners = {{-1, 1, 0, 0}, {-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}};
			Vector3f point = new Vector3f();
			for (int side = 0; side < 2; side++) {
				for (int i = 0; i < 4; i++) {
					float[] corner = corners[side == 0 ? i : 3 - i];
					rotation.transform(point.set(corner[0] * SIZE, corner[1] * SIZE, 0.0F))
							.add((float) center.x, (float) center.y, (float) center.z);
					consumer.addVertex(pose, point.x, point.y, point.z).setColor(-1).setUv(corner[2], corner[3]).setLight(LightTexture.FULL_BRIGHT);
				}
			}
		});
	}
}
