package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.combat.AimAssist;
import com.dev.client.module.combat.AttributeSwap;
import com.dev.client.module.combat.AutoAttack;
import com.dev.client.module.combat.Velocity;
import com.dev.client.module.movement.AirPlace;
import com.dev.client.module.movement.AutoBridger;
import com.dev.client.module.movement.AutoJump;
import com.dev.client.module.movement.Flight;
import com.dev.client.module.movement.SafeWalk;
import com.dev.client.module.movement.Speed;
import com.dev.client.module.movement.Sprint;
import com.dev.client.module.other.Reach;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.FreeLook;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.Zoom;
import com.dev.client.overlay.OverlayRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class PlayerHooks {
	private PlayerHooks() {
	}

	public static boolean startAttack(Minecraft mc) {
		if (ModuleManager.get(AttributeSwap.class).onAttackClick(mc)) {
			return true;
		}
		return Access.startAttack(mc);
	}

	public static void afterPick(Minecraft mc) {
		ModuleManager.get(AutoBridger.class).tick(mc);
		ModuleManager.get(AutoAttack.class).tick(mc);
		ModuleManager.get(AirPlace.class).tick(mc);
	}

	public static RenderTarget mainRenderTarget() {
		return OverlayRenderer.redirectTarget();
	}

	public static void beforeAiStep(LocalPlayer player) {
		ModuleManager.get(Sprint.class).beforeMovement(player);
	}

	public static boolean sprintKey(Input input) {
		return ModuleManager.get(Sprint.class).sprintKey(Minecraft.getInstance().player, input.sprint());
	}

	public static boolean moveRelative(Entity entity, float amount, Vec3 input) {
		Minecraft mc = Minecraft.getInstance();
		if (entity != mc.player) {
			return false;
		}
		if (ModuleManager.get(Flight.class).move(mc.player)) {
			return true;
		}
		if (ModuleManager.get(Overheat.class).moveRelative(entity, amount, input)) {
			return true;
		}
		Speed speed = ModuleManager.get(Speed.class);
		if (!speed.applies(mc.player)) {
			return false;
		}
		speed.force(mc.player);
		return true;
	}

	public static void beforeAttack(Player player, Entity target) {
		if (player == Minecraft.getInstance().player) {
			ModuleManager.get(AutoJump.class).onAttack((LocalPlayer) player, target);
		}
	}

	public static void afterAttack() {
		ModuleManager.get(Sprint.class).onAttack();
	}

	public static double entityRange(double original, Player player) {
		return player == Minecraft.getInstance().player ? ModuleManager.get(Reach.class).entityRange(original) : original;
	}

	public static double blockRange(double original, Player player) {
		return player == Minecraft.getInstance().player ? ModuleManager.get(Reach.class).blockRange(original) : original;
	}

	public static boolean stayOnGround(boolean original, Player player) {
		if (player == Minecraft.getInstance().player && ModuleManager.get(Overheat.class).isSliding()) {
			return false;
		}
		return original || player == Minecraft.getInstance().player && ModuleManager.get(SafeWalk.class).stopsAtEdges();
	}

	public static void beforeTurnPlayer(MouseHandler mouse, double movementTime) {
		if (!ModuleManager.get(Freecam.class).isActive()) {
			ModuleManager.get(AimAssist.class).apply(movementTime, Access.hasAccumulatedMouse(mouse));
		}
	}

	public static void beforeMouseMovement() {
		ModuleManager.get(AutoBridger.class).applyAim();
		ModuleManager.get(FreeLook.class).frame(Minecraft.getInstance());
	}

	public static void turn(LocalPlayer player, double yRot, double xRot) {
		double sensitivity = ModuleManager.get(Zoom.class).sensitivity();
		yRot *= sensitivity;
		xRot *= sensitivity;
		Freecam freecam = ModuleManager.get(Freecam.class);
		FreeLook freeLook = ModuleManager.get(FreeLook.class);
		if (freecam.isActive()) {
			freecam.turn(yRot, xRot);
		} else if (freeLook.capturesMouse()) {
			freeLook.turn(yRot, xRot);
		} else if (!ModuleManager.get(AutoBridger.class).blocksMouse()) {
			player.turn(yRot, xRot);
		}
	}

	public static boolean pushOutOfBlocks(LocalPlayer player, double x, double z) {
		return ModuleManager.get(Velocity.class).stopsBlockPush();
	}
}
