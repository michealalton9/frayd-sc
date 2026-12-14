package com.dev.client.module.movement;

import com.dev.client.hook.Access;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.combat.Hotbar;
import com.dev.client.module.movement.PathStep.Goal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

final class ElytraPilot {
	private static final int MIN_DURABILITY = 10;
	private static final double LOOK_AHEAD = 80.0;
	private static final double MAX_LOOK_AHEAD = 384.0;
	private static final int LOOK_AHEAD_TICKS = 60;
	private static final double CLIMB_MARGIN = 5.0;
	private static final float CLIMB_PITCH = -28.0F;
	private static final float GLIDE_PITCH = 3.0F;
	private static final float THRUST_PITCH = 4.0F;
	private static final float BRAKE_PITCH = -25.0F;
	private static final float LAND_PITCH = 32.0F;
	private static final double SLOW = 1.1;
	private static final int ROCKET_COOLDOWN = 30;
	private static final double LAND_CLEARANCE = 6.0;
	private static final int TAKEOFF_TIMEOUT = 40;
	private static final double CLIMB_OUT = 10.0;
	private static final int CLIMB_OUT_TICKS = 60;
	private static final float CLIMB_OUT_PITCH = -15.0F;
	private static final double SAFE_IMPACT = 0.25;
	private static final int REACTION_TICKS = 4;
	private static final double WALL_MARGIN = 6.0;
	private static final double MIN_RANGE = 48.0;
	private static final double MAX_RANGE = 384.0;
	private static final double LAND_SPEED = 0.6;
	private static final double DESCEND_SPEED = 1.2;
	private static final double SAFE_SINK = -0.45;
	private static final double FINAL_APPROACH = 12.0;
	private static final double SPEED_SLACK = 0.05;
	private static final double CHUNK_STEP = 8.0;
	private static final double EVADE_SPEED = 0.4;
	private static final int EVADE_REACTION = 3;
	private static final double EVADE_MARGIN = 2.0;
	private static final double DIVE_SPEED = -0.5;
	private static final int DIVE_TICKS = 6;
	private static final float EVADE_PITCH = -30.0F;
	private static final int EVADE_MIN_TICKS = 5;
	private static final int EVADE_TIMEOUT = 60;
	private static final int RECOVER_TICKS = 40;
	private static final double RECOVER_SPEED = 0.8;
	private static final double DYNAMIC_NEAR = 32.0;
	private static final int DYNAMIC_NEAR_TICKS = 30;
	private static final double DYNAMIC_CLEARANCE = 8.0;
	private static final double AIR_START_HEIGHT = 6.0;
	private static final Thrust GLIDE = new Thrust(false, 3.5, 0.0, 0.0);
	private static final float ROCKET_CLIMB_PITCH = -50.0F;
	private static final float DIVE_PITCH = 22.0F;
	private static final double CLIMB_ROCKET_SPEED = 0.3;
	private static final double GLIDE_ROCKET_SPEED = 0.9;
	private static final double GLIDE_BUILD_SPEED = 1.2;
	private static final double DIVE_ROOM = 30.0;
	private static final double CREATIVE_MAX_SINK = 2.0;
	private static final double SINK_RELEASE = 0.4;
	private static final float MANUAL_PITCH = 35.0F;
	private static final double VOID_PROBE = 3.0;

	private State state = State.IDLE;
	private int rocketCooldown;
	private int stateTicks;
	private boolean jumpHeld;
	private float evadeYaw;
	private Vec3 danger;
	private int recoverTicks;
	private boolean dynamic;
	private boolean sinkHeld;
	private boolean climbing;
	private boolean diving;
	private double heightOffset;
	private boolean captureOffset;
	private int lastManual;

	static boolean canFly(LocalPlayer player) {
		ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
		return !player.level().dimensionType().hasCeiling() && chest.has(DataComponents.GLIDER)
				&& (!chest.isDamageableItem() || chest.getMaxDamage() - chest.getDamageValue() > MIN_DURABILITY);
	}

	boolean active() {
		return this.state != State.IDLE;
	}

	boolean urgent() {
		return this.state == State.EVADE;
	}

	void start(Minecraft mc, LocalPlayer player) {
		this.stateTicks = 0;
		this.jumpHeld = false;
		this.sinkHeld = false;
		this.climbing = true;
		if (player.isFallFlying()) {
			this.state = heightAboveGround(mc, player) < CLIMB_OUT ? State.CLIMB : State.CRUISE;
		} else {
			this.state = State.TAKEOFF;
		}
	}

	static boolean canStartAirborne(Minecraft mc, LocalPlayer player) {
		if (player.isFallFlying()) {
			return true;
		}
		return !player.onGround() && !player.isInWater() && !player.isInLava() && !player.onClimbable() && !player.isPassenger()
				&& player.getDeltaMovement().y < 0.0 && heightAboveGround(mc, player) >= AIR_START_HEIGHT;
	}

	private static double heightAboveGround(Minecraft mc, LocalPlayer player) {
		return player.getY() - mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
	}

	void stop() {
		this.state = State.IDLE;
	}

	void resetHeight() {
		this.heightOffset = 0.0;
		this.captureOffset = false;
		this.lastManual = 0;
	}

	static boolean voidBelow(Minecraft mc, double x, double z) {
		ClientLevel level = mc.level;
		for (double[] offset : new double[][] {{0.0, 0.0}, {VOID_PROBE, 0.0}, {-VOID_PROBE, 0.0}, {0.0, VOID_PROBE}, {0.0, -VOID_PROBE}}) {
			int bx = Mth.floor(x + offset[0]);
			int bz = Mth.floor(z + offset[1]);
			if (!level.hasChunk(bx >> 4, bz >> 4)) {
				continue;
			}
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) > level.getMinY()) {
				return false;
			}
		}
		return level.hasChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
	}

	private boolean sink(Thrust thrust, double vy, double clearance) {
		double allowed = sinkLimit(thrust, clearance);
		if (this.sinkHeld) {
			if (vy <= -allowed) {
				this.sinkHeld = false;
			}
		} else if (vy > -allowed * SINK_RELEASE) {
			this.sinkHeld = true;
		}
		return this.sinkHeld;
	}

	private static double sinkLimit(Thrust thrust, double clearance) {
		if (!thrust.creative() || clearance < FINAL_APPROACH) {
			return -SAFE_SINK;
		}
		return Mth.clamp((clearance - FINAL_APPROACH) * 0.12 - SAFE_SINK, -SAFE_SINK, CREATIVE_MAX_SINK);
	}

	private PathWalker.Control manual(Minecraft mc, LocalPlayer player, HumanAim aim, Predicate<ItemStack> rockets, Thrust thrust, float yaw,
			int manual) {
		boolean lifts = thrust != null && thrust.lifts();
		if (!lifts) {
			aim.face(player, yaw, manual > 0 ? -MANUAL_PITCH : MANUAL_PITCH, false);
			if (manual > 0 && player.getDeltaMovement().length() < CLIMB_ROCKET_SPEED && Hotbar.find(player, rockets) != Hotbar.NOT_FOUND) {
				rocket(mc, player, rockets);
			}
			return new PathWalker.Control(false, false, false, false, manual > 0, manual < 0, false);
		}
		aim.face(player, yaw, thrust.creative() ? THRUST_PITCH : GLIDE_PITCH, false);
		double ahead = forwardSpeed(player, yaw);
		double target = thrust.safeSpeed(clearAhead(mc, player, yaw) - WALL_MARGIN);
		boolean pushes = thrust.pushes();
		boolean forward = pushes && ahead < target * 0.95;
		boolean back = pushes && ahead > target + SPEED_SLACK;
		boolean up = manual > 0 && !blockedAbove(mc.level, player, 2.0);
		return new PathWalker.Control(forward, back, false, false, up, manual < 0, forward);
	}

	PathWalker.Control tick(Minecraft mc, LocalPlayer player, HumanAim aim, Goal goal, Predicate<ItemStack> rockets, Plan plan) {
		this.dynamic = plan.dynamic();
		double cruiseHeight = plan.cruiseHeight();
		if (this.rocketCooldown > 0) {
			this.rocketCooldown--;
		}
		this.stateTicks++;
		ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
		if (!chest.has(DataComponents.GLIDER) && !player.isFallFlying()) {
			this.state = State.IDLE;
			return null;
		}
		ElytraFly fly = ModuleManager.get(ElytraFly.class);
		Thrust thrust = fly.isEnabled() ? Thrust.of(fly) : null;
		double distance = goal.distance(player.getX(), player.getZ());
		float yaw = (float) (Mth.atan2(goal.z() + 0.5 - player.getZ(), goal.x() + 0.5 - player.getX()) * Mth.RAD_TO_DEG) - 90.0F;
		if (this.recoverTicks > 0) {
			this.recoverTicks--;
		}
		if (player.isFallFlying() && (this.state == State.CLIMB || this.state == State.CRUISE || this.state == State.LAND)) {
			startEvadeIfNeeded(mc, player, thrust != null ? thrust : GLIDE);
		}
		boolean steering = player.isFallFlying() && (this.state == State.CLIMB || this.state == State.CRUISE || this.state == State.LAND);
		if (steering && plan.manual() != 0) {
			this.lastManual = plan.manual();
			this.sinkHeld = false;
			return manual(mc, player, aim, rockets, thrust, yaw, plan.manual());
		}
		if (this.lastManual != 0) {
			this.lastManual = 0;
			this.captureOffset = true;
			this.climbing = false;
		}
		if (plan.passThrough() && this.state == State.LAND) {
			this.state = State.CRUISE;
		}
		switch (this.state) {
			case TAKEOFF -> {
				aim.face(player, yaw, -10.0F, false);
				if (player.isFallFlying()) {
					boolean hasRockets = Hotbar.find(player, rockets) != Hotbar.NOT_FOUND;
					this.state = thrust != null || hasRockets ? State.CLIMB : State.CRUISE;
					this.stateTicks = 0;
					rocket(mc, player, rockets);
					return this.state == State.CLIMB ? climb(mc, player, aim, thrust, yaw) : PathWalker.Control.NONE;
				}
				if (this.stateTicks > TAKEOFF_TIMEOUT) {
					this.state = State.IDLE;
					return null;
				}
				boolean jump;
				if (player.onGround()) {
					jump = true;
				} else {
					jump = player.getDeltaMovement().y < 0.0 && !this.jumpHeld;
				}
				this.jumpHeld = jump;
				return new PathWalker.Control(true, false, false, false, jump, false, true);
			}
			case CLIMB -> {
				if (!player.isFallFlying()) {
					this.state = State.IDLE;
					return null;
				}
				double below = player.getY() - mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
				if (below >= CLIMB_OUT || this.stateTicks > CLIMB_OUT_TICKS) {
					this.state = State.CRUISE;
					this.stateTicks = 0;
				}
				return climb(mc, player, aim, thrust, yaw);
			}
			case EVADE -> {
				if (!player.isFallFlying()) {
					this.state = State.IDLE;
					return null;
				}
				return evade(mc, player, aim, rockets, thrust);
			}
			case CRUISE -> {
				if (!player.isFallFlying()) {
					this.state = State.IDLE;
					return null;
				}
				PathWalker.Control control = thrust != null ? cruiseWithThrust(mc, player, aim, rockets, cruiseHeight, thrust, yaw, distance)
						: cruise(mc, player, aim, rockets, cruiseHeight, plan.climbHeight(), yaw, distance);
				if (plan.passThrough() && this.state == State.LAND) {
					this.state = State.CRUISE;
				}
				return control;
			}
			case LAND -> {
				if (player.onGround() || player.isInWater() || !player.isFallFlying()) {
					this.state = State.IDLE;
					return null;
				}
				if (thrust != null) {
					return landWithThrust(mc, player, aim, thrust, yaw, distance);
				}
				if (voidBelow(mc, player.getX(), player.getZ())) {
					aim.face(player, yaw, CLIMB_OUT_PITCH, false);
					if (player.getDeltaMovement().length() < GLIDE_ROCKET_SPEED / 2.0 && Hotbar.find(player, rockets) != Hotbar.NOT_FOUND) {
						rocket(mc, player, rockets);
					}
					return PathWalker.Control.NONE;
				}
				double clearance = player.getY() - mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
				aim.face(player, yaw, clearance < LAND_CLEARANCE ? 0.0F : distance < 10.0 ? 45.0F : LAND_PITCH, false);
				return PathWalker.Control.NONE;
			}
			default -> {
				return null;
			}
		}
	}

	private PathWalker.Control cruise(Minecraft mc, LocalPlayer player, HumanAim aim, Predicate<ItemStack> rockets, double cruiseHeight,
			double climbHeight, float yaw, double distance) {
		double ground = groundAhead(mc, player, yaw, LOOK_AHEAD);
		double clearance = player.getY() - ground;
		boolean hasRockets = Hotbar.find(player, rockets) != Hotbar.NOT_FOUND;
		double speed = player.getDeltaMovement().length();
		double floor = wantedHeight(mc, player, yaw, LOOK_AHEAD, ground, cruiseHeight, speed);
		double top = floor + climbHeight;
		boolean unsafe = speed > GLIDE.safeSpeed(clearAhead(mc, player, yaw) - WALL_MARGIN);
		if (!hasRockets) {
			this.climbing = false;
		} else if (this.climbing) {
			if (player.getY() >= top) {
				this.climbing = false;
			}
		} else if (player.getY() < floor - CLIMB_MARGIN || speed < GLIDE_ROCKET_SPEED && player.getY() < floor + DIVE_ROOM) {
			this.climbing = true;
		}
		float pitch;
		if (unsafe) {
			pitch = CLIMB_PITCH;
		} else if (this.climbing) {
			pitch = ROCKET_CLIMB_PITCH;
			if (speed < CLIMB_ROCKET_SPEED) {
				rocket(mc, player, rockets);
			}
		} else {
			if (this.diving) {
				this.diving = speed < GLIDE_BUILD_SPEED && player.getY() > floor + DIVE_ROOM / 2.0;
			} else {
				this.diving = speed < GLIDE_ROCKET_SPEED && player.getY() > floor + DIVE_ROOM;
			}
			pitch = this.diving ? DIVE_PITCH : GLIDE_PITCH;
		}
		if (this.climbing) {
			this.diving = false;
		}
		if (!hasRockets && clearance < LAND_CLEARANCE * 2.0 || distance < Math.max(40.0, clearance * 1.4)) {
			this.state = State.LAND;
			this.stateTicks = 0;
		}
		aim.face(player, yaw, pitch, false);
		return PathWalker.Control.NONE;
	}

	private PathWalker.Control cruiseWithThrust(Minecraft mc, LocalPlayer player, HumanAim aim, Predicate<ItemStack> rockets,
			double cruiseHeight, Thrust thrust, float yaw, double distance) {
		double speed = horizontalSpeed(player);
		double ahead = forwardSpeed(player, yaw);
		double lookAhead = Mth.clamp(speed * LOOK_AHEAD_TICKS, LOOK_AHEAD, MAX_LOOK_AHEAD);
		double ground = groundAhead(mc, player, yaw, lookAhead);
		double clearance = player.getY() - ground;
		double wanted = wantedHeight(mc, player, yaw, lookAhead, ground, cruiseHeight, speed);
		double target = thrust.safeSpeed(clearAhead(mc, player, yaw) - WALL_MARGIN);
		boolean recovering = this.recoverTicks > 0;
		if (recovering) {
			target = Math.min(target, RECOVER_SPEED);
		}
		boolean fast = ahead > target + SPEED_SLACK;
		boolean slow = ahead < target * 0.95;
		Vertical vertical = vertical(mc, player, thrust, recovering || player.getY() < wanted - CLIMB_MARGIN, player.getY() > wanted + CLIMB_MARGIN * 2.0,
				clearance);
		float pitch = thrust.creative() ? THRUST_PITCH : GLIDE_PITCH;
		if (!thrust.lifts() && player.getY() < wanted - CLIMB_MARGIN) {
			pitch = CLIMB_PITCH;
		}
		if (fast && !thrust.pushes()) {
			pitch = BRAKE_PITCH;
		}
		if (!thrust.pushes() && slow && Hotbar.find(player, rockets) != Hotbar.NOT_FOUND && (speed < SLOW || player.getY() < wanted - CLIMB_MARGIN)) {
			rocket(mc, player, rockets);
		}
		double landAt = Math.max(Math.max(40.0, clearance * 1.4), thrust.stopDistance(speed) + clearance + 20.0);
		boolean stranded = !thrust.lifts() && !thrust.pushes() && Hotbar.find(player, rockets) == Hotbar.NOT_FOUND && clearance < LAND_CLEARANCE * 2.0;
		if (distance < landAt || stranded) {
			this.state = State.LAND;
			this.stateTicks = 0;
		}
		aim.face(player, yaw, pitch, false);
		boolean forward = slow && thrust.pushes();
		boolean back = fast && thrust.pushes();
		return new PathWalker.Control(forward, back, false, false, vertical.up(), vertical.down(), forward);
	}

	private PathWalker.Control landWithThrust(Minecraft mc, LocalPlayer player, HumanAim aim, Thrust thrust, float yaw, double distance) {
		double clearance = player.getY() - mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
		double speed = horizontalSpeed(player);
		double ahead = forwardSpeed(player, yaw);
		double target = Math.min(thrust.safeSpeed(clearAhead(mc, player, yaw) - WALL_MARGIN), thrust.safeSpeed(distance));
		if (clearance < FINAL_APPROACH) {
			target = Math.min(target, LAND_SPEED);
		}
		boolean fast = ahead > target + SPEED_SLACK;
		boolean slow = ahead < target * 0.95;
		boolean overVoid = voidBelow(mc, player.getX(), player.getZ());
		boolean descend = !overVoid && (speed <= Math.max(DESCEND_SPEED, target) || clearance > FINAL_APPROACH * 2.0);
		Vertical vertical;
		float pitch;
		if (thrust.lifts()) {
			double vy = player.getDeltaMovement().y;
			boolean down = descend && sink(thrust, vy, clearance);
			if (!descend) {
				this.sinkHeld = false;
			}
			boolean up = vy < -sinkLimit(thrust, clearance) - 0.1 || !descend && vy < (overVoid ? -0.05 : -0.2);
			vertical = new Vertical(up && !down, down);
			pitch = thrust.creative() ? 10.0F : 0.0F;
		} else {
			vertical = new Vertical(false, false);
			pitch = overVoid ? CLIMB_OUT_PITCH : fast ? BRAKE_PITCH : clearance < LAND_CLEARANCE ? 0.0F : distance < 10.0 ? 30.0F : 20.0F;
		}
		aim.face(player, yaw, pitch, false);
		boolean forward = slow && thrust.pushes();
		boolean back = fast && thrust.pushes();
		return new PathWalker.Control(forward, back, false, false, vertical.up(), vertical.down(), false);
	}

	private void startEvadeIfNeeded(Minecraft mc, LocalPlayer player, Thrust physics) {
		Vec3 motion = player.getDeltaMovement();
		Vec3 flat = new Vec3(motion.x, 0.0, motion.z);
		double speed = flat.length();
		boolean wall = false;
		if (speed >= EVADE_SPEED) {
			double range = Mth.clamp(speed * EVADE_REACTION + physics.stopDistance(speed) + 16.0, MIN_RANGE, MAX_RANGE);
			wall = speed * EVADE_REACTION + physics.stopDistance(speed) > clearDistance(mc.level, player, flat, range) - EVADE_MARGIN;
		}
		boolean dive = motion.y < DIVE_SPEED
				&& clearDistance(mc.level, player, motion, Math.max(MIN_RANGE, motion.length() * DIVE_TICKS * 2.0)) < motion.length() * DIVE_TICKS;
		if (!wall && !dive) {
			return;
		}
		this.danger = wall ? flat.normalize() : null;
		this.evadeYaw = wall ? (float) (Mth.atan2(flat.z, flat.x) * Mth.RAD_TO_DEG) - 90.0F + 180.0F : player.getYRot();
		this.state = State.EVADE;
		this.stateTicks = 0;
	}

	private PathWalker.Control evade(Minecraft mc, LocalPlayer player, HumanAim aim, Predicate<ItemStack> rockets, Thrust thrust) {
		aim.face(player, this.evadeYaw, EVADE_PITCH, false);
		Vec3 motion = player.getDeltaMovement();
		double toward = this.danger == null ? -motion.y : motion.x * this.danger.x + motion.z * this.danger.z;
		double settled = this.danger == null ? -DIVE_SPEED / 2.0 : 0.05;
		if (this.stateTicks >= EVADE_MIN_TICKS && toward <= settled || this.stateTicks > EVADE_TIMEOUT) {
			this.state = State.CRUISE;
			this.stateTicks = 0;
			this.recoverTicks = RECOVER_TICKS;
			return PathWalker.Control.NONE;
		}
		float off = Math.abs(Mth.wrapDegrees(player.getYRot() - this.evadeYaw));
		boolean pushes = thrust != null && thrust.pushes();
		boolean lifts = thrust != null && thrust.lifts();
		boolean forward = pushes && off < 60.0F;
		boolean back = pushes && off > 120.0F;
		if (!pushes && off < 45.0F && Hotbar.find(player, rockets) != Hotbar.NOT_FOUND) {
			rocket(mc, player, rockets);
		}
		boolean up = lifts && !blockedAbove(mc.level, player, 2.5);
		return new PathWalker.Control(forward, back, false, false, up, false, false);
	}

	private static PathWalker.Control climb(Minecraft mc, LocalPlayer player, HumanAim aim, Thrust thrust, float yaw) {
		boolean lifts = thrust != null && thrust.lifts();
		boolean pushes = thrust != null && thrust.pushes();
		aim.face(player, yaw, lifts ? (thrust.creative() ? THRUST_PITCH : CLIMB_OUT_PITCH) : CLIMB_PITCH, false);
		boolean wall = clearDistance(mc.level, player, Vec3.directionFromRotation(0.0F, yaw), MIN_RANGE) < WALL_MARGIN;
		boolean ceiling = blockedAbove(mc.level, player, 2.5);
		boolean forward = pushes && !wall;
		return new PathWalker.Control(forward, false, false, false, lifts && !ceiling, false, forward);
	}

	private static double forwardSpeed(LocalPlayer player, float yaw) {
		Vec3 heading = Vec3.directionFromRotation(0.0F, yaw);
		Vec3 delta = player.getDeltaMovement();
		return delta.x * heading.x + delta.z * heading.z;
	}

	private Vertical vertical(Minecraft mc, LocalPlayer player, Thrust thrust, boolean low, boolean high, double clearance) {
		if (!thrust.lifts()) {
			this.sinkHeld = false;
			return new Vertical(false, false);
		}
		double vy = player.getDeltaMovement().y;
		boolean ceiling = blockedAbove(mc.level, player, Math.max(2.0, vy * 6.0 + 1.5));
		boolean lowering = high && !low;
		boolean down = ceiling && vy > 0.1 || lowering && sink(thrust, vy, clearance);
		if (!lowering) {
			this.sinkHeld = false;
		}
		boolean up = !ceiling && (low || vy < -0.2 && !lowering || vy < -sinkLimit(thrust, clearance) - 0.1);
		return new Vertical(up && !down, down);
	}

	private static double horizontalSpeed(LocalPlayer player) {
		Vec3 delta = player.getDeltaMovement();
		return Math.sqrt(delta.x * delta.x + delta.z * delta.z);
	}

	private static double clearAhead(Minecraft mc, LocalPlayer player, float yaw) {
		ElytraFly fly = ModuleManager.get(ElytraFly.class);
		double top = fly.isEnabled() ? Thrust.of(fly).max() : GLIDE.max();
		Thrust physics = fly.isEnabled() ? Thrust.of(fly) : GLIDE;
		double range = Mth.clamp(top * REACTION_TICKS + physics.stopDistance(top) + WALL_MARGIN, MIN_RANGE, MAX_RANGE);
		double clear = clearDistance(mc.level, player, Vec3.directionFromRotation(0.0F, yaw), range);
		Vec3 motion = player.getDeltaMovement();
		Vec3 flat = new Vec3(motion.x, 0.0, motion.z);
		if (flat.lengthSqr() > 0.0025) {
			clear = Math.min(clear, clearDistance(mc.level, player, flat, range));
		}
		return clear;
	}

	private static double clearDistance(ClientLevel level, LocalPlayer player, Vec3 direction, double range) {
		Vec3 dir = direction.normalize();
		Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
		side = side.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : side.normalize();
		Vec3 base = player.position();
		double half = player.getBbWidth() / 2.0;
		double height = player.getBbHeight();
		double best = range;
		for (double sideways : new double[] {-half, half}) {
			for (double up : new double[] {0.05, height - 0.05}) {
				Vec3 from = base.add(side.scale(sideways)).add(0.0, up, 0.0);
				BlockHitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
				if (hit.getType() != HitResult.Type.MISS) {
					best = Math.min(best, hit.getLocation().distanceTo(from));
				}
			}
		}
		for (double step = 0.0; step <= best; step += CHUNK_STEP) {
			if (!level.hasChunkAt(BlockPos.containing(base.add(dir.scale(step))))) {
				return step;
			}
		}
		return best;
	}

	private static boolean blockedAbove(ClientLevel level, LocalPlayer player, double reach) {
		Vec3 from = player.position().add(0.0, player.getBbHeight(), 0.0);
		BlockHitResult hit = level.clip(new ClipContext(from, from.add(0.0, reach, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		return hit.getType() != HitResult.Type.MISS;
	}

	private void rocket(Minecraft mc, LocalPlayer player, Predicate<ItemStack> rockets) {
		if (this.rocketCooldown > 0 || !PathWalker.select(player, rockets)) {
			return;
		}
		Access.startUseItem(mc);
		this.rocketCooldown = ROCKET_COOLDOWN;
	}

	private double wantedHeight(Minecraft mc, LocalPlayer player, float yaw, double lookAhead, double highest, double cruiseHeight, double speed) {
		if (highest <= mc.level.getMinY()) {
			this.captureOffset = false;
			return player.getY();
		}
		double near = groundAhead(mc, player, yaw, Math.min(lookAhead, Math.max(DYNAMIC_NEAR, speed * DYNAMIC_NEAR_TICKS)));
		double base = this.dynamic ? Math.max(averageGroundAhead(mc, player, yaw, lookAhead) + cruiseHeight, near + DYNAMIC_CLEARANCE)
				: highest + cruiseHeight;
		if (this.captureOffset) {
			this.captureOffset = false;
			this.heightOffset = player.getY() - base;
		}
		return Math.max(base + this.heightOffset, near + DYNAMIC_CLEARANCE);
	}

	private static double averageGroundAhead(Minecraft mc, LocalPlayer player, float yaw, double lookAhead) {
		Vec3 heading = Vec3.directionFromRotation(0.0F, yaw);
		double total = 0.0;
		int count = 0;
		for (double step = 0.0; step <= lookAhead; step += 8.0) {
			int x = Mth.floor(player.getX() + heading.x * step);
			int z = Mth.floor(player.getZ() + heading.z * step);
			if (!mc.level.hasChunk(x >> 4, z >> 4)) {
				continue;
			}
			int height = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			if (height <= mc.level.getMinY()) {
				continue;
			}
			total += height;
			count++;
		}
		return count == 0 ? groundAhead(mc, player, yaw, lookAhead) : total / count;
	}

	private static double groundAhead(Minecraft mc, LocalPlayer player, float yaw, double lookAhead) {
		Vec3 heading = Vec3.directionFromRotation(0.0F, yaw);
		double highest = mc.level.getMinY();
		for (double step = 0.0; step <= lookAhead; step += 8.0) {
			int x = Mth.floor(player.getX() + heading.x * step);
			int z = Mth.floor(player.getZ() + heading.z * step);
			highest = Math.max(highest, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
		}
		return highest;
	}

	static Predicate<ItemStack> rockets(AutoUsables usables) {
		return stack -> usables.allows(stack) && stack.is(Items.FIREWORK_ROCKET);
	}

	private record Vertical(boolean up, boolean down) {
	}

	record Plan(double cruiseHeight, boolean dynamic, double climbHeight, boolean passThrough, int manual) {
	}

	private record Thrust(boolean creative, double max, double horizontal, double vertical) {
		private static final double PITCH_BRAKE = 0.03;
		private static final int MAX_STOP_TICKS = 600;

		static Thrust of(ElytraFly fly) {
			return new Thrust(fly.creativeFly(), fly.maxSpeedPerTick(), fly.horizontalPerTick(), fly.verticalPerTick());
		}

		boolean pushes() {
			return this.creative || this.horizontal > 0.0;
		}

		boolean lifts() {
			return this.creative || this.vertical > 0.0;
		}

		double stopDistance(double speed) {
			double friction = this.creative ? 0.09 : 0.01;
			double brake = this.creative ? Math.max(0.01, this.max / 5.0) : this.horizontal > 0.0 ? this.horizontal : PITCH_BRAKE;
			double distance = 0.0;
			double v = speed;
			for (int i = 0; i < MAX_STOP_TICKS && v > SAFE_IMPACT; i++) {
				distance += v;
				v = v * (1.0 - friction) - brake;
			}
			return distance;
		}

		double safeSpeed(double room) {
			if (room <= 0.0) {
				return 0.0;
			}
			double low = 0.0;
			double high = this.max;
			for (int i = 0; i < 20; i++) {
				double mid = (low + high) / 2.0;
				if (mid * REACTION_TICKS + stopDistance(mid) <= room) {
					low = mid;
				} else {
					high = mid;
				}
			}
			return low;
		}
	}

	private enum State {
		IDLE,
		TAKEOFF,
		CLIMB,
		CRUISE,
		EVADE,
		LAND
	}
}
