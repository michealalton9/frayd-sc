package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

final class GhostKidnap {
	private static final Identifier ANIMATION = Frayd.id("animations/kill_effect/kidnapage.json");
	private static final Identifier SKIN = Frayd.id("textures/kill_effect/ghost.png");
	private static final String GHOST_ROOT = "Controller";
	private static final String VICTIM_ROOT = "Controller2";
	private static final float RED = 0.75F;
	private static final float RED_SECONDS = 1.67F;
	private static final float FALLBACK_SECONDS = 3.0F;
	private static final float FADE_SECONDS = 0.25F;
	private static final float PLAYER_SCALE = 0.9375F;
	private static final float MODEL_OFFSET = -1.501F;
	private static final float UNIT = 1.0F / 16.0F;
	private static final float ROOT_Y = 24.0F;
	private static final float WAIST_Y = 12.0F;
	private static PlayerModel ghost;

	private final ClientLevel level;
	private final AvatarRenderState state;
	private final Identifier skin;
	private final Vec3 origin;
	private final Vec3 torso;
	private final Quaternionf facing;
	private final BedrockAnimation animation;
	private final float length;
	private final Map<String, RenderType> types = new HashMap<>();
	private int age;

	GhostKidnap(Minecraft mc, AvatarRenderState frozen, Vec3 origin, float top) {
		this.level = mc.level;
		this.state = frozen;
		this.state.nameTag = null;
		this.state.shadowRadius = 0.0F;
		this.state.shadowPieces.clear();
		this.state.displayFireAnimation = false;
		this.state.hasRedOverlay = false;
		this.state.deathTime = 0.0F;
		this.skin = frozen.skin == null ? null : frozen.skin.body().texturePath();
		this.origin = origin;
		this.torso = origin.add(0.0, top * 0.6, 0.0);
		this.facing = new Quaternionf().rotationY((180.0F - frozen.bodyRot) * Mth.DEG_TO_RAD);
		this.animation = BedrockAnimation.get(mc, ANIMATION);
		this.length = this.animation == null ? FALLBACK_SECONDS : this.animation.length;
	}

	boolean tick(ClientLevel current) {
		if (current != this.level) {
			return false;
		}
		this.age++;
		return seconds(0.0F) < this.length;
	}

	private float seconds(float partialTick) {
		return (this.age + partialTick) / 20.0F;
	}

	private float alpha(float time) {
		return Mth.clamp((this.length - time) / FADE_SECONDS, 0.0F, 1.0F);
	}

	void submit(Minecraft mc, PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector) {
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float time = seconds(partialTick);
		float alpha = alpha(time);
		if (alpha <= 0.0F) {
			return;
		}
		Vec3 cameraPos = camera.pos;
		poseStack.pushPose();
		poseStack.translate(this.origin.x - cameraPos.x, this.origin.y - cameraPos.y, this.origin.z - cameraPos.z);
		poseStack.mulPose(this.facing);
		if (this.animation != null) {
			Vector3f position = this.animation.position(VICTIM_ROOT, time).mul(UNIT * PLAYER_SCALE);
			Vector3f rotation = this.animation.rotation(VICTIM_ROOT, time).mul(Mth.DEG_TO_RAD);
			poseStack.translate(-position.x, position.y, position.z);
			poseStack.mulPose(new Quaternionf().rotationZYX(rotation.z, -rotation.y, -rotation.x));
		}
		poseStack.mulPose(new Quaternionf(this.facing).conjugate());
		mc.getEntityRenderDispatcher().submit(this.state, camera, 0.0, 0.0, 0.0, poseStack, StatueCollector.wrap(collector, this::renderType));
		poseStack.popPose();
		if (time < RED_SECONDS) {
			StopSign.submit(poseStack, camera, collector, this.torso);
		}
		submitGhost(mc, poseStack, cameraPos, time, alpha, collector);
	}

	private void submitGhost(Minecraft mc, PoseStack poseStack, Vec3 cameraPos, float time, float alpha, SubmitNodeCollector collector) {
		PlayerModel model = ghostModel(mc);
		if (model == null || this.animation == null) {
			return;
		}
		int color = Math.round(alpha * 255.0F) << 24 | 0xFFFFFF;
		poseStack.pushPose();
		poseStack.translate(this.origin.x - cameraPos.x, this.origin.y - cameraPos.y, this.origin.z - cameraPos.z);
		poseStack.mulPose(this.facing);
		poseStack.scale(-1.0F, -1.0F, 1.0F);
		poseStack.scale(PLAYER_SCALE, PLAYER_SCALE, PLAYER_SCALE);
		poseStack.translate(0.0F, MODEL_OFFSET, 0.0F);
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(SKIN), (pose, consumer) -> {
			poseGhost(model, time);
			PoseStack stack = new PoseStack();
			stack.last().set(pose);
			model.root().render(stack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
		});
		poseStack.popPose();
	}

	private static PlayerModel ghostModel(Minecraft mc) {
		if (ghost == null) {
			try {
				ghost = new PlayerModel(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
			} catch (RuntimeException e) {
				return null;
			}
		}
		return ghost;
	}

	private void poseGhost(PlayerModel model, float time) {
		Matrix4f root = bone(new Matrix4f(), GHOST_ROOT, time, 0.0F, ROOT_Y, 0.0F);
		Matrix4f waist = bone(new Matrix4f(root), "Waist", time, 0.0F, ROOT_Y - WAIST_Y, 0.0F);
		place(model.head, waist, "Head", time);
		place(model.body, waist, "Body", time);
		place(model.rightArm, waist, "Right Arm", time);
		place(model.leftArm, waist, "Left Arm", time);
		place(model.rightLeg, root, "Right Leg", time);
		place(model.leftLeg, root, "Left Leg", time);
	}

	private Matrix4f bone(Matrix4f parent, String name, float time, float pivotX, float pivotY, float pivotZ) {
		Vector3f position = this.animation.position(name, time);
		Vector3f rotation = this.animation.rotation(name, time).mul(Mth.DEG_TO_RAD);
		return parent.translate(pivotX + position.x, pivotY - position.y, pivotZ + position.z)
				.rotate(new Quaternionf().rotationZYX(rotation.z, rotation.y, rotation.x))
				.translate(-pivotX, -pivotY, -pivotZ);
	}

	private void place(ModelPart part, Matrix4f parent, String name, float time) {
		PartPose rest = part.getInitialPose();
		Vector3f position = this.animation.position(name, time);
		Vector3f rotation = this.animation.rotation(name, time).mul(Mth.DEG_TO_RAD);
		Matrix4f transform = new Matrix4f(parent)
				.translate(rest.x() + position.x, rest.y() - position.y, rest.z() + position.z)
				.rotate(new Quaternionf().rotationZYX(rotation.z, rotation.y, rotation.x));
		Vector3f pivot = transform.transformPosition(new Vector3f());
		Vector3f euler = transform.getNormalizedRotation(new Quaternionf()).getEulerAnglesZYX(new Vector3f());
		part.x = pivot.x;
		part.y = pivot.y;
		part.z = pivot.z;
		part.xRot = euler.x;
		part.yRot = euler.y;
		part.zRot = euler.z;
	}

	private RenderType renderType(RenderType original) {
		if (MidasRender.isArmorGlint(original)) {
			return alpha(seconds(0.0F)) < 1.0F ? null : original;
		}
		Identifier texture = MidasRender.sourceTexture(original);
		if (texture == null) {
			return null;
		}
		boolean isSkin = texture.equals(this.skin);
		return this.types.computeIfAbsent(isSkin ? texture + "|skin" : texture.toString(),
				key -> MidasRender.renderType(texture, () -> shaderData(isSkin)));
	}

	private Matrix4f shaderData(boolean isSkin) {
		float time = seconds(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
		return new Matrix4f(
				0.0F, 0.0F, 0.0F, 1.0F,
				-1.0E4F, 0.0F, 0.0F, alpha(time),
				isSkin && time < RED_SECONDS ? RED : 0.0F, 0.0F, 0.0F, 0.0F,
				0.0F, 0.0F, 0.0F, 0.0F);
	}
}
