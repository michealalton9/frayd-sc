package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

public class ElytraFly extends Module {
	private static final float CREATIVE_VERTICAL = 1.0F / 0.6F;
	private static final float VANILLA_VERTICAL = 3.0F;

	private final EnumSetting<Method> method = register(new EnumSetting<>("Method", Method.VANILLA_FLY));
	private final NumberSetting maxSpeed = register(new NumberSetting("Max Speed", 50, 1, 1000, 1, " b/s"));
	private final NumberSetting verticalAcceleration = register(new NumberSetting("Vertical Acceleration", 4, 0, 50, 0.5, " b/s²"));
	private final NumberSetting horizontalAcceleration = register(new NumberSetting("Horizontal Acceleration", 1, 0, 50, 0.5, " b/s²"));
	private final BooleanSetting funny = register(new BooleanSetting("Funny stupid setting", false));

	private boolean limitSpeed;
	private boolean creative;
	private float savedFlyingSpeed;

	public ElytraFly() {
		super("ElytraFly", Category.MOVEMENT, "Fly with an elytra without rockets.");
		this.verticalAcceleration.visibleWhen(() -> this.method.get() == Method.VANILLA_FLY);
		this.horizontalAcceleration.visibleWhen(() -> this.method.get() == Method.VANILLA_FLY);
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || !player.isFallFlying()) {
			return;
		}
		if (this.method.get() == Method.CREATIVE_FLY) {
			this.creative = true;
			this.limitSpeed = true;
			return;
		}
		Vec3 delta = player.getDeltaMovement();
		Input keys = player.input.keyPresses;
		double vertical = this.verticalAcceleration.get() / 20.0;
		if (keys.jump()) {
			delta = delta.add(0.0, vertical, 0.0);
		}
		if (keys.shift()) {
			delta = delta.subtract(0.0, vertical, 0.0);
		}
		float yaw = player.getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw)).scale(this.horizontalAcceleration.get() / 20.0);
		if (keys.forward()) {
			delta = delta.add(forward);
		}
		if (keys.backward()) {
			delta = delta.subtract(forward);
		}
		player.setDeltaMovement(delta);
		this.limitSpeed = true;
	}

	boolean creativeFly() {
		return this.method.get() == Method.CREATIVE_FLY;
	}

	double maxSpeedPerTick() {
		return this.maxSpeed.get() / 20.0;
	}

	double horizontalPerTick() {
		return this.horizontalAcceleration.get() / 20.0;
	}

	double verticalPerTick() {
		return this.verticalAcceleration.get() / 20.0;
	}

	public boolean funnyPose(LocalPlayer player) {
		return isEnabled() && this.funny.get() && player.isFallFlying();
	}

	public void endTick() {
		this.limitSpeed = false;
	}

	public void beforeAiStep(LocalPlayer player) {
		if (!this.creative) {
			return;
		}
		Abilities abilities = player.getAbilities();
		player.stopFallFlying();
		abilities.flying = true;
		this.savedFlyingSpeed = abilities.getFlyingSpeed();
		abilities.setFlyingSpeed((float) (this.maxSpeed.get() / 100.0));
	}

	public void afterAiStep(LocalPlayer player) {
		if (!this.creative) {
			return;
		}
		Abilities abilities = player.getAbilities();
		if (abilities.flying) {
			player.startFallFlying();
		}
		abilities.flying = false;
		abilities.setFlyingSpeed(this.savedFlyingSpeed);
		this.creative = false;
	}

	public float verticalFlySpeed(float flyingSpeed) {
		return this.creative ? flyingSpeed * CREATIVE_VERTICAL / VANILLA_VERTICAL : flyingSpeed;
	}

	public boolean mutesElytraSound() {
		return this.creative;
	}

	public Vec3 limit(Entity entity, Vec3 movement, MoverType type) {
		Minecraft mc = Minecraft.getInstance();
		if (!this.limitSpeed || type != MoverType.SELF || entity != mc.player) {
			return movement;
		}
		double max = this.maxSpeed.get() / 20.0;
		if (movement.length() > max) {
			movement = movement.normalize().scale(max);
		}
		entity.setDeltaMovement(movement);
		return movement;
	}

	public enum Method {
		VANILLA_FLY("Vanilla Fly"),
		CREATIVE_FLY("Creative Fly");

		private final String label;

		Method(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
