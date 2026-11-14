package com.dev.client.module.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

final class PlayerVisuals {
	private static final double RAINBOW_CYCLE_MILLIS = 10_000.0;
	private static final float GREEN_HUE = 1.0F / 3.0F;
	static final double FAR_DISTANCE = 64.0;

	private PlayerVisuals() {
	}

	static List<AbstractClientPlayer> targets(Minecraft mc, boolean showInvisible, boolean ignoreBots) {
		List<AbstractClientPlayer> targets = new ArrayList<>();
		if (mc.level == null || mc.player == null) {
			return targets;
		}
		for (AbstractClientPlayer player : mc.level.players()) {
			if (isTarget(mc, player, showInvisible, ignoreBots)) {
				targets.add(player);
			}
		}
		return targets;
	}

	static boolean isTarget(Minecraft mc, Player player, boolean showInvisible, boolean ignoreBots) {
		if (player == mc.player || mc.player == null || !player.isAlive() || player.isSpectator()) {
			return false;
		}
		if (player.isInvisible() && !showInvisible) {
			return false;
		}
		if (!inView(mc, player)) {
			return false;
		}
		ClientPacketListener connection = mc.getConnection();
		return !ignoreBots || connection == null || connection.getPlayerInfo(player.getUUID()) != null;
	}

	static int color(PlayerColorMode mode, int staticColor, boolean rainbow, double rainbowSpeed, Minecraft mc, Entity entity) {
		if (rainbow) {
			return rainbow(rainbowSpeed);
		}
		return switch (mode) {
			case STATIC -> staticColor;
			case HEALTH -> entity instanceof LivingEntity living ? healthColor(living) : staticColor;
			case DISTANCE -> mc.player == null ? staticColor : distanceColor(entity.distanceTo(mc.player));
			case TEAM -> ARGB.opaque(entity.getTeamColor());
		};
	}

	static int distanceColor(double distance) {
		return Mth.hsvToArgb(GREEN_HUE * (float) Mth.clamp(distance / FAR_DISTANCE, 0.0, 1.0), 0.8F, 1.0F, 0xFF);
	}

	static boolean inView(Minecraft mc, Entity entity) {
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		int renderDistance = mc.options.getEffectiveRenderDistance();
		return entity.shouldRender(camera.x, camera.y, camera.z)
				&& Math.abs(chunk(entity.getX()) - chunk(camera.x)) <= renderDistance
				&& Math.abs(chunk(entity.getZ()) - chunk(camera.z)) <= renderDistance;
	}

	private static int chunk(double coordinate) {
		return Mth.floor(coordinate) >> 4;
	}

	static int rainbow(double speed) {
		float hue = (float) ((System.currentTimeMillis() * speed / RAINBOW_CYCLE_MILLIS) % 1.0);
		return Mth.hsvToArgb(hue, 0.75F, 1.0F, 0xFF);
	}

	static int healthColor(LivingEntity entity) {
		return Mth.hsvToArgb(GREEN_HUE * health(entity), 0.8F, 1.0F, 0xFF);
	}

	static float health(LivingEntity entity) {
		float max = entity.getMaxHealth();
		return max <= 0.0F ? 0.0F : Mth.clamp((entity.getHealth() + entity.getAbsorptionAmount()) / max, 0.0F, 1.0F);
	}
}
