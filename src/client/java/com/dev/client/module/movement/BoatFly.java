package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;

public class BoatFly extends Module {
	private static final double DIAGONAL = 1.0 / Math.sqrt(2.0);

	private final NumberSetting speed = register(new NumberSetting("Speed", 10, 0, 50, 0.5, " b/s"));
	private final NumberSetting verticalSpeed = register(new NumberSetting("Vertical Speed", 6, 0, 20, 0.5, " b/s"));
	private final NumberSetting fallSpeed = register(new NumberSetting("Fall Speed", 0.1, 0, 10, 0.05, " b/s"));
	private final BooleanSetting cancelServerPackets = register(new BooleanSetting("Cancel Server Packets", false));

	public BoatFly() {
		super("BoatFly", Category.MOVEMENT, "Transforms your boat into a plane: fly where you look, jump to rise, sprint to sink.");
	}

	public Vec3 move(AbstractBoat boat) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || boat.getControllingPassenger() != player) {
			return null;
		}
		boat.setYRot(player.getYRot());
		Vec3 horizontal = horizontalVelocity(player, this.speed.get());
		double velY = 0.0;
		if (mc.options.keyJump.isDown()) {
			velY += this.verticalSpeed.get() / 20.0;
		}
		if (mc.screen == null && ScreenMovement.isHeld(mc.getWindow(), mc.options.keySprint)) {
			velY -= this.verticalSpeed.get() / 20.0;
		} else {
			velY -= this.fallSpeed.get() / 20.0;
		}
		Vec3 velocity = new Vec3(horizontal.x, velY, horizontal.z);
		boat.setDeltaMovement(velocity);
		return velocity;
	}

	public boolean blocksTurning() {
		return isEnabled();
	}

	public boolean cancelsServerPackets() {
		return isEnabled() && this.cancelServerPackets.get();
	}

	private static Vec3 horizontalVelocity(LocalPlayer player, double bps) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
		Vec3 right = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
		Input keys = player.input.keyPresses;
		double velX = 0.0;
		double velZ = 0.0;
		boolean straight = false;
		if (keys.forward()) {
			velX += forward.x / 20.0 * bps;
			velZ += forward.z / 20.0 * bps;
			straight = true;
		}
		if (keys.backward()) {
			velX -= forward.x / 20.0 * bps;
			velZ -= forward.z / 20.0 * bps;
			straight = true;
		}
		boolean side = false;
		if (keys.right()) {
			velX += right.x / 20.0 * bps;
			velZ += right.z / 20.0 * bps;
			side = true;
		}
		if (keys.left()) {
			velX -= right.x / 20.0 * bps;
			velZ -= right.z / 20.0 * bps;
			side = true;
		}
		if (straight && side) {
			velX *= DIAGONAL;
			velZ *= DIAGONAL;
		}
		return new Vec3(velX, 0.0, velZ);
	}
}
