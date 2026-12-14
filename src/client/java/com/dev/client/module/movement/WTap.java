package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.Freecam;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

public class WTap extends Module {
	private static final double SPRINT_SPEED = 0.28;
	private static final double AIM_COS = 0.5;
	private static final double REACH_MARGIN = 0.2;
	private static final double BACK_MARGIN = 0.6;
	private static final float CHARGE = 0.9F;
	private static final int LEAD_TICKS = 1;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.AUTO));
	private final NumberSetting spacing = register(new NumberSetting("Spacing", 2.8, 1.5, 4.0, 0.1, " blocks"));
	private final NumberSetting maxTap = register(new NumberSetting("Max Tap", 6, 1, 10, 1, " ticks"));
	private final BooleanSetting str = register(new BooleanSetting("STR", true));

	private final Random random = new Random();
	private Entity target;
	private int elapsed;
	private int minTicks;
	private boolean resprint;

	public WTap() {
		super("W-Tap", Category.MOVEMENT,
				"Resets your sprint after every hit, yours or AutoAttack's, so each one deals sprint knockback, and backs off to keep your spacing. It only takes over W and S; strafing stays yours.");
	}

	@Override
	protected void onDisable() {
		this.target = null;
		this.resprint = false;
	}

	public void onAttack(LocalPlayer player, Entity target) {
		if (!isEnabled() || !(target instanceof LivingEntity) || !player.isSprinting() || !canTap(player)) {
			return;
		}
		this.target = target;
		this.elapsed = 0;
		this.minTicks = this.str.get() && this.random.nextBoolean() ? 2 : 1;
	}

	public Input input(Input keys) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (this.target == null) {
			return resprint(keys);
		}
		if (!isEnabled() || player == null || !canTap(player) || !this.target.isAlive() || this.target.isRemoved()) {
			this.target = null;
			return keys;
		}
		Tap tap = step(player);
		this.elapsed++;
		if (tap == Tap.DONE) {
			this.target = null;
			this.resprint = true;
			return resprint(keys);
		}
		return new Input(false, tap == Tap.BACK, keys.left(), keys.right(), keys.jump(), keys.shift(), false);
	}

	private Input resprint(Input keys) {
		if (!this.resprint) {
			return keys;
		}
		this.resprint = false;
		if (!keys.forward() || keys.backward()) {
			return keys;
		}
		return new Input(true, false, keys.left(), keys.right(), keys.jump(), keys.shift(), true);
	}

	private Tap step(LocalPlayer player) {
		Vec3 eyes = player.getEyePosition();
		Vec3 toTarget = this.target.getBoundingBox().getCenter().subtract(eyes);
		Vec3 flat = new Vec3(toTarget.x, 0.0, toTarget.z);
		Vec3 direction = flat.lengthSqr() < 1.0E-6 ? Vec3.ZERO : flat.normalize();
		double distance = Math.sqrt(this.target.getBoundingBox().distanceToSqr(eyes));
		Vec3 relative = motion(this.target).subtract(motion(player));
		double predicted = distance + relative.dot(direction);
		boolean tooClose = predicted < this.spacing.get() - BACK_MARGIN;
		Tap hold = switch (this.mode.get()) {
			case W_TAP -> Tap.RELEASE;
			case S_TAP -> Tap.BACK;
			case AUTO -> tooClose ? Tap.BACK : Tap.RELEASE;
		};
		if (this.elapsed < this.minTicks) {
			return hold;
		}
		if (this.elapsed >= this.maxTap.get().intValue()) {
			return Tap.DONE;
		}
		Vec3 look = Vec3.directionFromRotation(0.0F, player.getYRot());
		double aim = look.dot(direction);
		if (aim < AIM_COS) {
			return Tap.DONE;
		}
		if (predicted >= this.spacing.get()) {
			return Tap.DONE;
		}
		double toReach = Math.max(0.0, predicted - (player.entityInteractionRange() - REACH_MARGIN));
		double ticksToReach = toReach / (SPRINT_SPEED * aim);
		if (chargeTicks(player) <= ticksToReach + LEAD_TICKS) {
			return Tap.DONE;
		}
		return hold;
	}

	private static int chargeTicks(LocalPlayer player) {
		float scale = player.getAttackStrengthScale(0.5F);
		if (scale >= CHARGE) {
			return 0;
		}
		return (int) Math.ceil((CHARGE - scale) * player.getCurrentItemAttackStrengthDelay());
	}

	private static Vec3 motion(Entity entity) {
		return new Vec3(entity.getX() - entity.xo, 0.0, entity.getZ() - entity.zo);
	}

	private static boolean canTap(LocalPlayer player) {
		return Minecraft.getInstance().screen == null
				&& !player.getAbilities().flying && !player.isFallFlying() && !player.isPassenger()
				&& !player.isInWater() && !player.isInLava()
				&& !ModuleManager.get(AutoBridger.class).isEnabled()
				&& !ModuleManager.get(Freecam.class).isActive();
	}

	private enum Tap {
		RELEASE,
		BACK,
		DONE
	}

	public enum Mode {
		AUTO("Auto"),
		W_TAP("W-Tap"),
		S_TAP("S-Tap");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
