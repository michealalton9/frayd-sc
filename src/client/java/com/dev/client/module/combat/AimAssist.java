package com.dev.client.module.combat;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.MouseSteps;
import com.dev.client.module.other.NotMyFriendlies;
import com.dev.client.setting.AimRegionSetting;
import com.dev.client.setting.AimRegionSetting.Point;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;
import java.util.UUID;

public class AimAssist extends Module {
	private static final double MAX_RATE = 12.0;
	private static final double MIN_TARGET_HEIGHT = 1.0;
	private static final double TURN_SCALE = 0.15;
	private static final double MODEL_WIDTH_RATIO = 0.5;
	private static final long MIN_SPOT_MILLIS = 600;
	private static final long MAX_SPOT_MILLIS = 1500;
	private static final double MAX_SPEED_VARIATION = 0.5;
	private static final double MAX_JITTER = 0.12;
	private static final double MAX_PAUSE_RATE = 1.5;
	private static final long MIN_PAUSE_MILLIS = 40;
	private static final long MAX_PAUSE_MILLIS = 120;

	private final BooleanSetting onlyWhileAiming = register(new BooleanSetting("Mouse Move Only", true));
	private final BooleanSetting instantLook = register(new BooleanSetting("Instant Look", false));
	private final BooleanSetting targetLastHit = register(new BooleanSetting("Target Last Hit", false));
	private final NumberSetting speed = register(new NumberSetting("Speed", 25, 1, 100, 1, "%"));
	private final NumberSetting searchAngle = register(new NumberSetting("Search Angle", 60, 1, 360, 1, "°"));
	private final NumberSetting distance = register(new NumberSetting("Distance", 6, 1, 64, 1, " blocks"));
	private final BooleanSetting throughWalls = register(new BooleanSetting("Through Walls", false));
	private final EnumSetting<AimPoint> aimPoint = register(new EnumSetting<>("Aim At", AimPoint.BODY));
	private final AimRegionSetting customArea = register(new AimRegionSetting("Custom Area"));
	private final BooleanSetting ridgedAim = register(new BooleanSetting("Ridged Aim", true));
	private final NumberSetting ridgedness = register(new NumberSetting("Ridgedness", 50, 0, 100, 1, "%"));

	private final Random random = new Random();
	private Player spotTarget;
	private Point spot;
	private long spotUntil;
	private final MouseSteps mouseSteps = new MouseSteps();
	private long pausedUntil;
	private UUID lastHit;

	public AimAssist() {
		super("AimAssist", Category.COMBAT, "Smoothly pulls your aim toward the nearest player, like a controller's aim assist.");
		this.customArea.visibleWhen(() -> this.aimPoint.get() == AimPoint.CUSTOM);
		this.ridgedness.visibleWhen(this.ridgedAim::get);
		this.speed.activeWhen(() -> !this.instantLook.get());
		this.ridgedAim.activeWhen(() -> !this.instantLook.get());
		this.ridgedness.activeWhen(() -> !this.instantLook.get());
	}

	@Override
	protected void onDisable() {
		this.lastHit = null;
	}

	public void onDamage(ClientboundDamageEventPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.level == null || mc.player == null || packet.getSource(mc.level).getEntity() != mc.player) {
			return;
		}
		if (mc.level.getEntity(packet.entityId()) instanceof Player target && target != mc.player) {
			this.lastHit = target.getUUID();
		}
	}

	public void apply(double frameTime, boolean aiming) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || player.isSpectator()) {
			return;
		}
		if (this.onlyWhileAiming.get() && !aiming) {
			return;
		}

		Player target = findTarget(mc, player);
		if (target == null) {
			this.spotTarget = null;
			return;
		}

		Vec3 eye = player.getEyePosition();
		Vec3 diff = aimAt(target, eye).subtract(eye);
		double horizontal = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
		float targetYaw = (float) (Mth.atan2(diff.z, diff.x) * Mth.RAD_TO_DEG) - 90.0F;
		float targetPitch = (float) -(Mth.atan2(diff.y, horizontal) * Mth.RAD_TO_DEG);

		double yawDelta = Mth.wrapDegrees(targetYaw - player.getYRot());
		double pitchDelta = targetPitch - player.getXRot();

		if (this.instantLook.get()) {
			player.turn(yawDelta / TURN_SCALE, pitchDelta / TURN_SCALE);
			return;
		}

		double rate = MAX_RATE * (this.speed.get() / 100.0);
		double factor = 1.0 - Math.exp(-rate * Math.min(frameTime, 0.1));
		double yawTurn = yawDelta * factor;
		double pitchTurn = pitchDelta * factor;

		if (this.ridgedAim.get()) {
			turnRidged(mc, player, yawTurn, pitchTurn, frameTime);
		} else {
			player.turn(yawTurn / TURN_SCALE, pitchTurn / TURN_SCALE);
		}
	}

	private Vec3 aimAt(Player target, Vec3 eye) {
		List<Point> points = this.customArea.points();
		if (this.aimPoint.get() != AimPoint.CUSTOM || points.isEmpty()) {
			return this.aimPoint.get().locate(target);
		}
		long now = System.currentTimeMillis();
		if (target != this.spotTarget || now >= this.spotUntil || this.spot == null) {
			this.spot = randomSpot(points);
			this.spotTarget = target;
			this.spotUntil = now + MIN_SPOT_MILLIS + this.random.nextLong(MAX_SPOT_MILLIS - MIN_SPOT_MILLIS + 1);
		}
		return onModel(target, eye, this.spot);
	}

	private Point randomSpot(List<Point> points) {
		if (points.size() == 1) {
			return points.getFirst();
		}
		Point a = points.get(0);
		Point b = points.get(1);
		return new Point(Mth.lerp(this.random.nextDouble(), a.u(), b.u()), Mth.lerp(this.random.nextDouble(), a.v(), b.v()));
	}

	private static Vec3 onModel(Player target, Vec3 eye, Point point) {
		AABB box = target.getBoundingBox();
		double height = box.getYsize();
		Vec3 feet = new Vec3((box.minX + box.maxX) / 2.0, box.minY, (box.minZ + box.maxZ) / 2.0);
		Vec3 toTarget = new Vec3(feet.x - eye.x, 0.0, feet.z - eye.z);
		Vec3 right = toTarget.lengthSqr() < 1.0E-6 ? Vec3.ZERO : new Vec3(-toTarget.z, 0.0, toTarget.x).normalize();
		double halfWidth = height * MODEL_WIDTH_RATIO / 2.0;
		return feet.add(right.scale(point.u() * halfWidth)).add(0.0, point.v() * height, 0.0);
	}

	private void turnRidged(Minecraft mc, LocalPlayer player, double yawTurn, double pitchTurn, double frameTime) {
		double strength = this.ridgedness.get() / 100.0;
		long now = System.currentTimeMillis();
		if (now < this.pausedUntil) {
			return;
		}
		double pauseChance = 1.0 - Math.exp(-MAX_PAUSE_RATE * strength * Math.min(frameTime, 0.1));
		if (this.random.nextDouble() < pauseChance) {
			this.pausedUntil = now + MIN_PAUSE_MILLIS + this.random.nextLong(MAX_PAUSE_MILLIS - MIN_PAUSE_MILLIS + 1);
			return;
		}

		double speedScale = 1.0 + (this.random.nextDouble() * 2.0 - 1.0) * MAX_SPEED_VARIATION * strength;
		yawTurn = yawTurn * speedScale + this.random.nextGaussian() * MAX_JITTER * strength;
		pitchTurn = pitchTurn * speedScale + this.random.nextGaussian() * MAX_JITTER * strength * 0.6;

		this.mouseSteps.turn(mc, player, yawTurn, pitchTurn);
	}

	private Player findTarget(Minecraft mc, LocalPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1.0F);
		double range = this.distance.get();
		double maxDistSqr = range * range;
		double halfCone = this.searchAngle.get() / 2.0;
		AimPoint point = this.aimPoint.get();

		AABB area = player.getBoundingBox().inflate(range);
		Player best = null;
		double bestAngle = Double.MAX_VALUE;
		Player locked = lockedTarget(mc);

		for (Player entity : mc.level.getEntitiesOfClass(Player.class, area, e -> isValidTarget(player, e) && (locked == null || e == locked))) {
			Vec3 toTarget = point.locate(entity).subtract(eye);
			if (toTarget.lengthSqr() > maxDistSqr) {
				continue;
			}
			double angle = Math.toDegrees(Math.acos(Mth.clamp(look.dot(toTarget.normalize()), -1.0, 1.0)));
			if (angle > halfCone || angle >= bestAngle) {
				continue;
			}
			if (!this.throughWalls.get() && !player.hasLineOfSight(entity)) {
				continue;
			}
			best = entity;
			bestAngle = angle;
		}
		return best;
	}

	private Player lockedTarget(Minecraft mc) {
		if (!this.targetLastHit.get() || this.lastHit == null) {
			return null;
		}
		Player target = mc.level.getPlayerByUUID(this.lastHit);
		if (target == null || target.isDeadOrDying() || target.isRemoved()) {
			this.lastHit = null;
			return null;
		}
		return target;
	}

	private static boolean isValidTarget(LocalPlayer player, Player entity) {
		return entity != player
				&& (entity.getBoundingBox().getYsize() >= MIN_TARGET_HEIGHT || entity.isVisuallyCrawling())
				&& entity.isAlive()
				&& !NotMyFriendlies.isFriend(entity)
				&& !entity.isSpectator()
				&& !entity.isInvisible()
				&& !player.isPassengerOfSameVehicle(entity);
	}
}
