package com.dev.client.module.movement;

import com.dev.client.hook.Access;
import com.dev.client.module.combat.Hotbar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

final class BoatDriver {
	private static final int WATER_SAMPLES = 9;
	private static final int WATER_NEEDED = 6;
	private static final double SAMPLE_FROM = 2.0;
	private static final double SAMPLE_STEP = 1.5;
	private static final int PLACE_TIMEOUT = 40;
	private static final int MOUNT_TIMEOUT = 60;
	private static final int BREAK_TIMEOUT = 60;
	private static final int BREAK_EVERY = 5;
	private static final int STUCK_TICKS = 30;
	private static final double STUCK_SPEED = 0.03;
	private static final double STEER_DEADBAND = 6.0;
	private static final double PUSH_ANGLE = 50.0;
	private static final int COOLDOWN = 100;

	private State state = State.IDLE;
	private int timer;
	private int stuck;
	private int cooldown;
	private AbstractBoat boat;
	private PathWalker.Control control = PathWalker.Control.NONE;

	void reset(Minecraft mc) {
		this.state = State.IDLE;
		this.boat = null;
		this.timer = 0;
		this.stuck = 0;
		this.control = PathWalker.Control.NONE;
		if (mc.options != null) {
			mc.options.keyUse.setDown(false);
		}
	}

	boolean active(LocalPlayer player) {
		return this.state != State.IDLE || player.getVehicle() instanceof AbstractBoat;
	}

	PathWalker.Control control() {
		return this.control;
	}

	void cool() {
		if (this.cooldown > 0) {
			this.cooldown--;
		}
	}

	boolean wants(Minecraft mc, LocalPlayer player, Vec3 target) {
		if (this.cooldown > 0 || player.isPassenger() || !player.onGround() && !player.isInWater()) {
			return false;
		}
		if (Hotbar.find(player, stack -> stack.getItem() instanceof BoatItem) == Hotbar.NOT_FOUND) {
			return false;
		}
		Vec3 direction = flat(target.subtract(player.position()));
		return direction != null && waterAhead(mc.level, player.position(), direction) >= WATER_NEEDED;
	}

	void start() {
		this.state = State.PLACING;
		this.timer = 0;
		this.boat = null;
	}

	void tick(Minecraft mc, LocalPlayer player, HumanAim aim, Vec3 target, boolean pickUp) {
		this.control = PathWalker.Control.NONE;
		if (player.getVehicle() instanceof AbstractBoat riding && this.state != State.LEAVING) {
			this.boat = riding;
			this.state = State.DRIVING;
		}
		this.timer++;
		switch (this.state) {
			case PLACING -> place(mc, player, aim, target);
			case MOUNTING -> mount(mc, player, aim);
			case DRIVING -> drive(mc, player, aim, target);
			case LEAVING -> leave(player, pickUp);
			case BREAKING -> breakBoat(mc, player, aim);
			default -> {
			}
		}
	}

	private void place(Minecraft mc, LocalPlayer player, HumanAim aim, Vec3 target) {
		Vec3 direction = flat(target.subtract(player.position()));
		int slot = Hotbar.find(player, stack -> stack.getItem() instanceof BoatItem);
		BlockPos water = direction == null ? null : firstWater(mc.level, player, direction);
		if (slot == Hotbar.NOT_FOUND || water == null || this.timer > PLACE_TIMEOUT) {
			giveUp();
			return;
		}
		AbstractBoat placed = nearestBoat(mc, player, 5.0);
		if (placed != null) {
			this.boat = placed;
			this.state = State.MOUNTING;
			this.timer = 0;
			return;
		}
		Hotbar.select(player, slot);
		aim.look(player, Vec3.atCenterOf(water).add(0.0, 0.4, 0.0), true);
		if (aim.settled(player) && this.timer % 4 == 0) {
			Access.startUseItem(mc);
		}
	}

	private void mount(Minecraft mc, LocalPlayer player, HumanAim aim) {
		if (this.boat == null || !this.boat.isAlive() || this.timer > MOUNT_TIMEOUT) {
			giveUp();
			return;
		}
		Vec3 center = this.boat.getBoundingBox().getCenter();
		if (player.getEyePosition().distanceTo(center) > 2.5) {
			this.control = PathWalker.keys(player, center.subtract(player.position()), false);
		}
		aim.look(player, center, true);
		if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == this.boat && this.timer % 4 == 0) {
			Access.startUseItem(mc);
		}
	}

	private void drive(Minecraft mc, LocalPlayer player, HumanAim aim, Vec3 target) {
		if (!(player.getVehicle() instanceof AbstractBoat boat)) {
			this.state = State.IDLE;
			return;
		}
		this.boat = boat;
		Vec3 offset = target.subtract(boat.position());
		Vec3 direction = flat(offset);
		if (direction == null) {
			this.state = State.LEAVING;
			this.timer = 0;
			return;
		}
		float wanted = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F;
		double turn = Mth.wrapDegrees(wanted - boat.getYRot());
		aim.face(player, wanted, 12.0F, false);
		boolean left = turn < -STEER_DEADBAND;
		boolean right = turn > STEER_DEADBAND;
		boolean forward = Math.abs(turn) < PUSH_ANGLE;
		this.control = new PathWalker.Control(forward, false, left, right, false, false, false);
		double speed = boat.getDeltaMovement().horizontalDistance();
		this.stuck = forward && speed < STUCK_SPEED ? this.stuck + 1 : 0;
		Vec3 heading = Vec3.directionFromRotation(0.0F, boat.getYRot());
		boolean shore = waterAhead(mc.level, boat.position(), direction) < WATER_NEEDED / 2;
		if (this.stuck > STUCK_TICKS || shore && Math.abs(turn) < 30.0 && landAt(mc.level, boat.position().add(heading.scale(2.0)))) {
			this.state = State.LEAVING;
			this.timer = 0;
		}
	}

	private void leave(LocalPlayer player, boolean pickUp) {
		if (player.isPassenger()) {
			this.control = new PathWalker.Control(false, false, false, false, false, true, false);
			if (this.timer > 20) {
				giveUp();
			}
			return;
		}
		this.cooldown = COOLDOWN;
		this.state = pickUp && this.boat != null && this.boat.isAlive() ? State.BREAKING : State.IDLE;
		this.timer = 0;
	}

	private void breakBoat(Minecraft mc, LocalPlayer player, HumanAim aim) {
		if (this.boat == null || !this.boat.isAlive() || this.timer > BREAK_TIMEOUT || player.distanceTo(this.boat) > 5.0) {
			this.state = State.IDLE;
			this.boat = null;
			return;
		}
		aim.look(player, this.boat.getBoundingBox().getCenter(), true);
		if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == this.boat && this.timer % BREAK_EVERY == 0) {
			Access.startAttack(mc);
		}
	}

	private void giveUp() {
		this.state = State.IDLE;
		this.cooldown = COOLDOWN;
		this.boat = null;
	}

	private static AbstractBoat nearestBoat(Minecraft mc, LocalPlayer player, double range) {
		AbstractBoat best = null;
		double bestDistance = range;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof AbstractBoat boat && boat.getPassengers().isEmpty()) {
				double distance = boat.distanceTo(player);
				if (distance < bestDistance) {
					best = boat;
					bestDistance = distance;
				}
			}
		}
		return best;
	}

	private static Vec3 flat(Vec3 offset) {
		Vec3 flat = new Vec3(offset.x, 0.0, offset.z);
		return flat.lengthSqr() < 1.0 ? null : flat.normalize();
	}

	private static int waterAhead(Level level, Vec3 from, Vec3 direction) {
		int count = 0;
		for (int i = 0; i < WATER_SAMPLES; i++) {
			Vec3 at = from.add(direction.scale(SAMPLE_FROM + i * SAMPLE_STEP));
			if (surfaceWater(level, at) != null) {
				count++;
			}
		}
		return count;
	}

	private static BlockPos firstWater(Level level, LocalPlayer player, Vec3 direction) {
		for (double distance = 1.0; distance <= 4.0; distance += 0.5) {
			BlockPos water = surfaceWater(level, player.position().add(direction.scale(distance)));
			if (water != null) {
				return water;
			}
		}
		return null;
	}

	private static BlockPos surfaceWater(Level level, Vec3 at) {
		BlockPos base = BlockPos.containing(at);
		for (int dy = 1; dy >= -2; dy--) {
			BlockPos pos = base.offset(0, dy, 0);
			if (level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos).isSource() && level.getBlockState(pos.above()).isAir()) {
				return pos;
			}
		}
		return null;
	}

	private static boolean landAt(Level level, Vec3 at) {
		BlockPos pos = BlockPos.containing(at);
		return !level.getFluidState(pos).is(FluidTags.WATER) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
				|| !level.getFluidState(pos.below()).is(FluidTags.WATER) && level.getFluidState(pos).isEmpty();
	}

	private enum State {
		IDLE,
		PLACING,
		MOUNTING,
		DRIVING,
		LEAVING,
		BREAKING
	}
}
