package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.ElytraFly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class FunnyFlight {
	private static final Identifier ANIMATION = Frayd.id("animations/elytra_fly/funny.json");
	private static final String ROOT = "Controller";
	private static final float ROOT_Y = 12.0F;

	private static AvatarRenderState current;
	private static float time;

	private FunnyFlight() {
	}

	public static void beforeEntities(Minecraft mc, LevelRenderState levelState) {
		current = null;
		if (mc.player == null || !ModuleManager.get(ElytraFly.class).funnyPose(mc.player)) {
			return;
		}
		BedrockAnimation animation = BedrockAnimation.get(mc, ANIMATION);
		if (animation == null || animation.length <= 0.0F) {
			return;
		}
		for (EntityRenderState state : levelState.entityRenderStates) {
			if (state instanceof AvatarRenderState avatar && avatar.id == mc.player.getId()) {
				avatar.isFallFlying = false;
				current = avatar;
				float ticks = mc.player.tickCount + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
				time = (ticks / 20.0F) % animation.length;
				return;
			}
		}
	}

	public static void pose(Object model, Object state) {
		if (current == null || state != current || !(model instanceof HumanoidModel<?> humanoid)) {
			return;
		}
		BedrockAnimation animation = BedrockAnimation.get(Minecraft.getInstance(), ANIMATION);
		if (animation == null) {
			return;
		}
		Matrix4f root = bone(animation, new Matrix4f(), ROOT, 0.0F, ROOT_Y, 0.0F);
		place(animation, humanoid.head, root, "head");
		place(animation, humanoid.body, root, "body");
		place(animation, humanoid.rightArm, root, "right_arm");
		place(animation, humanoid.leftArm, root, "left_arm");
		place(animation, humanoid.rightLeg, root, "Right_leg");
		place(animation, humanoid.leftLeg, root, "Left_leg");
	}

	private static Matrix4f bone(BedrockAnimation animation, Matrix4f parent, String name, float pivotX, float pivotY, float pivotZ) {
		Vector3f position = animation.position(name, time);
		Vector3f rotation = animation.rotation(name, time).mul(Mth.DEG_TO_RAD);
		return parent.translate(pivotX + position.x, pivotY - position.y, pivotZ + position.z)
				.rotate(new Quaternionf().rotationZYX(rotation.z, rotation.y, rotation.x))
				.translate(-pivotX, -pivotY, -pivotZ);
	}

	private static void place(BedrockAnimation animation, ModelPart part, Matrix4f parent, String name) {
		PartPose rest = part.getInitialPose();
		Vector3f position = animation.position(name, time);
		Vector3f rotation = animation.rotation(name, time).mul(Mth.DEG_TO_RAD);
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
}
