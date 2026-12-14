package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class CleanSpeed extends Module {
	private static final double VANILLA_GROUND_SPEED = 2.1585;

	private final NumberSetting speed = register(new NumberSetting("Speed", 0, 0, 40, 0.5, " b/s"));
	private final BooleanSetting inLiquids = register(new BooleanSetting("In Liquids", false));
	private final BooleanSetting whenSneaking = register(new BooleanSetting("When Sneaking", false));
	private final BooleanSetting onlyOnGround = register(new BooleanSetting("Only On Ground", false));

	public CleanSpeed() {
		super("CleanSpeed", Category.MOVEMENT, "Raises your top speed the vanilla way: you still speed up, slow down and take knockback like normal.");
		this.speed.displayAs(value -> value == 0 ? "Normal" : (value % 1 == 0 ? Integer.toString((int) value) : Double.toString(value)) + " b/s");
	}

	public boolean moveRelative(LocalPlayer player, float amount, Vec3 input) {
		if (!applies(player)) {
			return false;
		}
		double factor = factor(player);
		if (factor == 1.0) {
			return false;
		}
		double lengthSqr = input.lengthSqr();
		if (lengthSqr < 1.0E-7) {
			return true;
		}
		Vec3 scaled = (lengthSqr > 1.0 ? input.normalize() : input).scale(amount);
		float yaw = player.getYRot() * Mth.DEG_TO_RAD;
		float sin = Mth.sin(yaw);
		float cos = Mth.cos(yaw);
		double x = (scaled.x * cos - scaled.z * sin) * factor;
		double z = (scaled.z * cos + scaled.x * sin) * factor;
		player.setDeltaMovement(player.getDeltaMovement().add(x, scaled.y, z));
		return true;
	}

	private boolean applies(LocalPlayer player) {
		if (!isEnabled() || player.getAbilities().flying || player.isFallFlying() || player.isPassenger()) {
			return false;
		}
		if (!this.inLiquids.get() && (player.isInWater() || player.isInLava())) {
			return false;
		}
		if (!this.whenSneaking.get() && player.isShiftKeyDown()) {
			return false;
		}
		return !this.onlyOnGround.get() || player.onGround();
	}

	private double factor(LocalPlayer player) {
		double vanilla = player.getSpeed() * VANILLA_GROUND_SPEED;
		if (this.speed.get() <= 0 || vanilla < 1.0E-6) {
			return 1.0;
		}
		return this.speed.get() / 20.0 / vanilla;
	}
}
