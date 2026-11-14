package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public class Speed extends Module {
	private static final double VANILLA_GROUND_SPEED = 2.1585;

	private final NumberSetting speed = register(new NumberSetting("Speed", 0, 0, 40, 0.5, " b/s"));
	private final BooleanSetting inLiquids = register(new BooleanSetting("In Liquids", false));
	private final BooleanSetting whenSneaking = register(new BooleanSetting("When Sneaking", false));
	private final BooleanSetting onlyOnGround = register(new BooleanSetting("Only On Ground", false));

	public Speed() {
		super("Speed", Category.MOVEMENT, "Moves you at a set speed in the exact direction you press, instantly, and nothing can push you.");
		this.speed.displayAs(value -> value == 0 ? "Normal" : (value % 1 == 0 ? Integer.toString((int) value) : Double.toString(value)) + " b/s");
	}

	public boolean applies(LocalPlayer player) {
		return applies(player, player.onGround());
	}

	public boolean applies(LocalPlayer player, boolean onGround) {
		if (!isEnabled() || player.getAbilities().flying || player.isFallFlying() || player.isPassenger()) {
			return false;
		}
		if (!this.inLiquids.get() && (player.isInWater() || player.isInLava())) {
			return false;
		}
		if (!this.whenSneaking.get() && player.isShiftKeyDown()) {
			return false;
		}
		return !this.onlyOnGround.get() || onGround;
	}

	public void force(LocalPlayer player) {
		Vec3 horizontal = horizontal(player);
		player.setDeltaMovement(horizontal.x, player.getDeltaMovement().y, horizontal.z);
	}

	public double perTick(LocalPlayer player) {
		return this.speed.get() > 0 ? this.speed.get() / 20.0 : player.getSpeed() * VANILLA_GROUND_SPEED;
	}

	public Vec3 horizontal(LocalPlayer player) {
		Vec2 input = player.input.getMoveVector();
		double length = Math.sqrt(input.x * input.x + input.y * input.y);
		if (length < 1.0E-4) {
			return Vec3.ZERO;
		}
		double perTick = perTick(player);
		double strafe = input.x / length * perTick;
		double forward = input.y / length * perTick;
		float yaw = player.getYRot() * Mth.DEG_TO_RAD;
		double sin = Mth.sin(yaw);
		double cos = Mth.cos(yaw);
		return new Vec3(strafe * cos - forward * sin, 0.0, forward * cos + strafe * sin);
	}
}
