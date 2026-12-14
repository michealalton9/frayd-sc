package com.dev.client.module.combat;

import com.dev.client.gui.FraydScreens;
import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.MouseSteps;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class DieDieDieDie extends Module {
	private static final double VANILLA = 3.0;
	private static final double MAX_RATE = 40.0;
	private static final double AIM_EXTRA = 3.0;
	private static final double ON_TARGET = 0.05;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.AURA));
	private final NumberSetting range = register(new NumberSetting("Range", VANILLA, 1, 6, 0.1, " blocks"));
	private final BooleanSetting incomingOnly = register(new BooleanSetting("Incoming Only", false));
	private final BooleanSetting rotate = register(new BooleanSetting("Rotate", true));
	private final BooleanSetting throughWalls = register(new BooleanSetting("Through Walls", false));
	private final NumberSetting speed = register(new NumberSetting("Speed", 60, 1, 100, 1, "%"));
	private final NumberSetting searchAngle = register(new NumberSetting("Search Angle", 120, 1, 360, 1, "°"));

	private final MouseSteps mouseSteps = new MouseSteps();
	private ShulkerBullet aimTarget;
	private long lastFrame;

	public DieDieDieDie() {
		super("DIEDIEDIEDIE", Category.COMBAT, "A kill aura just for shulker bullets: shoots them down before they reach you.");
		this.range.displayAs(blocks -> Math.abs(blocks - VANILLA) < 1.0E-6 ? "Vanilla" : String.format("%.1f blocks", blocks));
		this.rotate.visibleWhen(() -> this.mode.get() == Mode.AURA);
		this.throughWalls.visibleWhen(() -> this.mode.get() == Mode.AURA);
		this.speed.visibleWhen(() -> this.mode.get() == Mode.LEGIT);
		this.searchAngle.visibleWhen(() -> this.mode.get() == Mode.LEGIT);
	}

	@Override
	protected void onDisable() {
		this.aimTarget = null;
		this.mouseSteps.reset();
	}

	public boolean isAiming() {
		return isEnabled() && this.aimTarget != null;
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null || !canAct(mc, player)) {
			this.aimTarget = null;
			return;
		}
		if (this.mode.get() == Mode.AURA) {
			this.aimTarget = null;
			aura(mc, player);
		} else if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof ShulkerBullet bullet
				&& isValid(player, bullet, reach(player), false)) {
			Access.startAttack(mc);
		}
	}

	public void applyAim() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		long now = System.nanoTime();
		double frameTime = this.lastFrame == 0 ? 0.0 : (now - this.lastFrame) / 1.0E9;
		this.lastFrame = now;
		if (!isEnabled() || this.mode.get() != Mode.LEGIT || player == null || mc.level == null || !canAct(mc, player)) {
			this.aimTarget = null;
			return;
		}
		this.aimTarget = findLegitTarget(player);
		if (this.aimTarget == null) {
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 diff = this.aimTarget.getBoundingBox().getCenter().subtract(eye);
		double yawDelta = Mth.wrapDegrees(yawOf(diff) - player.getYRot());
		double pitchDelta = pitchOf(diff) - player.getXRot();
		if (Math.abs(yawDelta) < ON_TARGET && Math.abs(pitchDelta) < ON_TARGET) {
			return;
		}
		double rate = MAX_RATE * (this.speed.get() / 100.0);
		double factor = 1.0 - Math.exp(-rate * Math.min(frameTime, 0.1));
		this.mouseSteps.turn(mc, player, yawDelta * factor, pitchDelta * factor);
	}

	private void aura(Minecraft mc, LocalPlayer player) {
		double reach = reach(player);
		Vec3 eye = player.getEyePosition();
		ShulkerBullet best = null;
		double bestDistance = Double.MAX_VALUE;
		for (ShulkerBullet bullet : mc.level.getEntitiesOfClass(ShulkerBullet.class, player.getBoundingBox().inflate(reach + 1.0))) {
			if (!isValid(player, bullet, reach, !this.throughWalls.get())) {
				continue;
			}
			double distance = bullet.getBoundingBox().distanceToSqr(eye);
			if (distance < bestDistance) {
				best = bullet;
				bestDistance = distance;
			}
		}
		if (best == null) {
			return;
		}
		if (this.rotate.get()) {
			Vec3 diff = best.getBoundingBox().getCenter().subtract(eye);
			float yaw = player.getYRot() + Mth.wrapDegrees(yawOf(diff) - player.getYRot());
			float pitch = Mth.clamp(pitchOf(diff), -90.0F, 90.0F);
			player.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, player.onGround(), player.horizontalCollision));
			Access.setRotationLast(player, yaw, pitch);
		}
		mc.gameMode.attack(player, best);
		player.swing(InteractionHand.MAIN_HAND);
	}

	private ShulkerBullet findLegitTarget(LocalPlayer player) {
		double reach = reach(player) + AIM_EXTRA;
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1.0F);
		double halfCone = this.searchAngle.get() / 2.0;
		ShulkerBullet best = null;
		double bestAngle = Double.MAX_VALUE;
		for (ShulkerBullet bullet : player.level().getEntitiesOfClass(ShulkerBullet.class, player.getBoundingBox().inflate(reach + 1.0))) {
			if (!isValid(player, bullet, reach, true)) {
				continue;
			}
			Vec3 to = bullet.getBoundingBox().getCenter().subtract(eye);
			double angle = Math.toDegrees(Math.acos(Mth.clamp(look.dot(to.normalize()), -1.0, 1.0)));
			if (bullet == this.aimTarget) {
				angle -= 15.0;
			}
			if (angle <= halfCone && angle < bestAngle) {
				best = bullet;
				bestAngle = angle;
			}
		}
		return best;
	}

	private boolean isValid(LocalPlayer player, ShulkerBullet bullet, double reach, boolean needsSight) {
		if (!bullet.isAlive() || bullet.isRemoved()) {
			return false;
		}
		Vec3 eye = player.getEyePosition();
		if (bullet.getBoundingBox().distanceToSqr(eye) > reach * reach) {
			return false;
		}
		if (this.incomingOnly.get() && !incoming(bullet, eye)) {
			return false;
		}
		return !needsSight || player.hasLineOfSight(bullet);
	}

	private static boolean incoming(ShulkerBullet bullet, Vec3 eye) {
		Vec3 motion = bullet.position().subtract(bullet.xo, bullet.yo, bullet.zo);
		if (motion.lengthSqr() < 1.0E-6) {
			motion = bullet.getDeltaMovement();
		}
		return motion.dot(eye.subtract(bullet.getBoundingBox().getCenter())) > 0.0;
	}

	private double reach(LocalPlayer player) {
		double value = this.range.get();
		return Math.abs(value - VANILLA) < 1.0E-6 ? player.entityInteractionRange() : value;
	}

	private static boolean canAct(Minecraft mc, LocalPlayer player) {
		return !FraydScreens.pausesAutomation(mc) && !player.isSpectator() && !player.isUsingItem();
	}

	private static float yawOf(Vec3 diff) {
		return (float) (Mth.atan2(diff.z, diff.x) * Mth.RAD_TO_DEG) - 90.0F;
	}

	private static float pitchOf(Vec3 diff) {
		return (float) -(Mth.atan2(diff.y, Math.sqrt(diff.x * diff.x + diff.z * diff.z)) * Mth.RAD_TO_DEG);
	}

	public enum Mode {
		AURA("Aura"),
		LEGIT("Legit");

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
