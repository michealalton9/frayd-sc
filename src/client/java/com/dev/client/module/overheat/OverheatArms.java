package com.dev.client.module.overheat;

import com.dev.Frayd;
import com.zigythebird.playeranim.animation.PlayerAnimResources;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranimcore.animation.Animation;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonConfiguration;
import com.zigythebird.playeranimcore.api.firstPerson.FirstPersonMode;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;

final class OverheatArms {
	private static final Identifier IDLE = Frayd.id("overheat_idle");
	private static final Identifier WALL_GRAB = Frayd.id("overheat_wall_grab");
	private static final Identifier WALL_GRAB_MIRRORED = Frayd.id("overheat_wall_grab_mirrored");
	private static final Identifier WALL_GRAB_OUT = Frayd.id("overheat_wall_grab_out");
	private static final Identifier WALL_GRAB_OUT_MIRRORED = Frayd.id("overheat_wall_grab_out_mirrored");
	private static final int LAYER_PRIORITY = 1000;
	private static final int FADE_IN_TICKS = 3;
	private static final int OUT_BLEND_TICKS = 2;
	private static final int OUT_LENGTH_TICKS = 7;
	private static final boolean AUTHORED_SIDE_POSITIVE = true;

	private static LocalPlayer owner;
	private static PlayerAnimationController controller;
	private static boolean wallGrab;
	private static boolean mirrored;
	private static int outTicks;

	private OverheatArms() {
	}

	static void tick(Minecraft mc, Overheat module) {
		LocalPlayer player = mc.player;
		if (player != owner) {
			owner = player;
			controller = player != null ? attach(player, module) : null;
			resetState();
		}
		if (controller == null) {
			return;
		}
		if (!module.isEnabled() || !module.showsArms() || !player.getMainHandItem().isEmpty()) {
			stop();
			return;
		}
		OverheatFx fx = module.fx();
		boolean grab = fx.wallAnimActive();
		boolean flip = grab ? fx.wallSidePositive() != AUTHORED_SIDE_POSITIVE : mirrored;
		if (!controller.isActive()) {
			play(grab ? grab(flip) : IDLE, 0);
			outTicks = 0;
		} else if (grab && (!wallGrab || flip != mirrored)) {
			play(grab(flip), FADE_IN_TICKS);
			outTicks = 0;
		} else if (!grab && wallGrab) {
			play(flip ? WALL_GRAB_OUT_MIRRORED : WALL_GRAB_OUT, OUT_BLEND_TICKS);
			outTicks = OUT_LENGTH_TICKS;
		} else if (!grab && outTicks > 0 && --outTicks == 0) {
			play(IDLE, 0);
		}
		wallGrab = grab;
		mirrored = flip;
	}

	static boolean isPlaying() {
		return controller != null && controller.isActive();
	}

	static void stop() {
		if (controller != null && controller.isActive()) {
			controller.stopTriggeredAnimation();
			controller.stop();
		}
		resetState();
	}

	private static PlayerAnimationController attach(LocalPlayer player, Overheat module) {
		PlayerAnimationController created = new PlayerAnimationController(player, (animationController, data, setter) -> PlayState.STOP);
		created.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
		created.setFirstPersonConfiguration(new FirstPersonConfiguration()
				.setShowRightArm(true)
				.setShowLeftArm(true)
				.setShowRightItem(false)
				.setShowLeftItem(false));
		created.addModifierLast(new HeadLock(player, module));
		PlayerAnimationAccess.getPlayerAnimManager(player).addAnimLayer(LAYER_PRIORITY, created);
		return created;
	}

	private static void resetState() {
		wallGrab = false;
		mirrored = false;
		outTicks = 0;
	}

	private static Identifier grab(boolean flip) {
		return flip ? WALL_GRAB_MIRRORED : WALL_GRAB;
	}

	private static void play(Identifier id, int fadeTicks) {
		Animation animation = PlayerAnimResources.getAnimation(id);
		if (animation == null) {
			return;
		}
		if (fadeTicks > 0) {
			controller.replaceAnimationWithFade(AbstractFadeModifier.functionalFadeIn(fadeTicks, OverheatArms::smoothFade), animation);
		} else {
			controller.triggerAnimation(animation);
		}
	}

	private static float smoothFade(String bone, float progress) {
		return 0.5F * (progress + 3.0F * progress * progress - 2.0F * progress * progress * progress);
	}
}
