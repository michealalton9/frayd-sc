package com.dev.client.module.overheat;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Iterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

public final class ArmsPass {
	private static AvatarRenderState held;
	private static CameraRenderState heldCamera;
	private static GpuBufferSlice worldProjection;
	private static ProjectionType worldProjectionType;

	private ArmsPass() {
	}

	public static void takeFromWorld(Minecraft mc, Overheat module, LevelRenderState levelState) {
		held = null;
		Entity viewer = mc.getCameraEntity();
		if (viewer == null || !module.armsPlaying() || mc.gameRenderer.getMainCamera().isDetached()
				|| !mc.options.getCameraType().isFirstPerson()) {
			return;
		}
		Iterator<EntityRenderState> states = levelState.entityRenderStates.iterator();
		while (states.hasNext()) {
			if (states.next() instanceof AvatarRenderState avatar && avatar.id == viewer.getId()) {
				states.remove();
				held = avatar;
				heldCamera = levelState.cameraRenderState;
				worldProjection = RenderSystem.getProjectionMatrixBuffer();
				worldProjectionType = RenderSystem.getProjectionType();
				return;
			}
		}
	}

	public static void drawInHandPass(Minecraft mc, Matrix4f view) {
		AvatarRenderState state = held;
		held = null;
		if (state == null || heldCamera == null || worldProjection == null) {
			return;
		}
		GameRenderer gameRenderer = mc.gameRenderer;
		FeatureRenderDispatcher features = gameRenderer.getFeatureRenderDispatcher();
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		features.renderAllFeatures();
		buffers.endBatch();
		GpuBufferSlice handProjection = RenderSystem.getProjectionMatrixBuffer();
		ProjectionType handProjectionType = RenderSystem.getProjectionType();
		RenderSystem.setProjectionMatrix(worldProjection, worldProjectionType);
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix().mul(view);
		Vec3 camera = heldCamera.pos;
		mc.getEntityRenderDispatcher().submit(state, heldCamera, state.x - camera.x, state.y - camera.y, state.z - camera.z,
				new PoseStack(), gameRenderer.getSubmitNodeStorage());
		features.renderAllFeatures();
		buffers.endBatch();
		modelView.popMatrix();
		RenderSystem.setProjectionMatrix(handProjection, handProjectionType);
	}
}
