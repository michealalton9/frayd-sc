package com.dev.client.module.overheat;

import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractModifier;
import com.zigythebird.playeranimcore.bones.PlayerAnimBone;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class HeadLock extends AbstractModifier {
	private static final float EYE_PIVOT_Y = -1.9F;
	private static final float ARM_PIVOT_X = 5.0F;
	private static final float ARM_PIVOT_Y = 2.0F;

	private final Player player;
	private final Overheat module;

	HeadLock(Player player, Overheat module) {
		this.player = player;
		this.module = module;
	}

	@Override
	public PlayerAnimBone get3DTransform(PlayerAnimBone bone) {
		PlayerAnimBone base = super.get3DTransform(bone);
		boolean right = "right_arm".equals(base.getName());
		if (!right && !"left_arm".equals(base.getName())) {
			return base;
		}
		float pivotX = right ? -ARM_PIVOT_X : ARM_PIVOT_X;
		Quaternionf head = headRotation(OverheatFx.partialTick());
		Vector3f euler = new Quaternionf(head)
				.mul(new Quaternionf().rotationZYX(base.getRotZ(), base.getRotY(), base.getRotX()))
				.getEulerAnglesZYX(new Vector3f());
		base.setRotX(euler.x);
		base.setRotY(euler.y);
		base.setRotZ(euler.z);
		Vector3f orbit = head.transform(new Vector3f(base.getPosX() + pivotX, ARM_PIVOT_Y - base.getPosY() - EYE_PIVOT_Y, base.getPosZ()));
		base.setPosX(orbit.x - pivotX);
		base.setPosY(ARM_PIVOT_Y - (orbit.y + EYE_PIVOT_Y));
		base.setPosZ(orbit.z);
		return base;
	}

	private Quaternionf headRotation(float partialTick) {
		OverheatFx fx = this.module.fx();
		float blend = fx.wallAnchorBlend();
		float anchored = Mth.rotLerp(blend, this.player.getViewYRot(partialTick) + fx.armStickYaw(), fx.wallAnchorYaw());
		float yaw = Mth.wrapDegrees(anchored - Mth.rotLerp(partialTick, this.player.yBodyRotO, this.player.yBodyRot));
		float pitch = Mth.lerp(blend, this.player.getViewXRot(partialTick) + fx.armStickPitch(), 0.0F);
		return new Quaternionf()
				.rotationZYX(0.0F, yaw * Mth.DEG_TO_RAD, pitch * Mth.DEG_TO_RAD)
				.rotateZ(this.module.viewRoll() * Mth.DEG_TO_RAD);
	}
}
