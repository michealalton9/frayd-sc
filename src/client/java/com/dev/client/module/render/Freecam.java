package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Freecam extends Module {
	private static final double START_DISTANCE = 2.0;
	private static final double WALL_MARGIN = 0.2;
	private static final double TURN_SCALE = 0.15;

	private final NumberSetting speed = register(new NumberSetting("Speed", 10, 1, 50, 1, " b/s"));
	private final NumberSetting sprintBoost = register(new NumberSetting("Sprint Boost", 2, 1, 5, 0.5, "x"));
	private final NumberSetting smoothness = register(new NumberSetting("Smoothness", 50, 0, 100, 1, "%"));
	private final BooleanSetting disableIfHit = register(new BooleanSetting("Disable If Hit", true));
	private final BooleanSetting interact = register(new BooleanSetting("Interact From Camera", true));

	private boolean placed;
	private Level level;
	private Vec3 position = Vec3.ZERO;
	private Vec3 previousPosition = Vec3.ZERO;
	private Vec3 velocity = Vec3.ZERO;
	private float yaw;
	private float pitch;
	private int lastHurtTime;
	private Orbit orbit;
	private boolean controlled;

	public Freecam() {
		super("Freecam", Category.RENDER, "Fly the camera around freely while your player stays put.");
	}

	@Override
	protected void onEnable() {
		this.placed = false;
		this.orbit = null;
		this.controlled = false;
	}

	@Override
	protected void onDisable() {
		this.placed = false;
		this.orbit = null;
		this.controlled = false;
		SmartCull.sync(Minecraft.getInstance());
	}

	public boolean isActive() {
		return isEnabled() && this.placed;
	}

	public void tick(Minecraft mc) {
		SmartCull.sync(mc);
		LocalPlayer player = mc.player;
		if (!isEnabled()) {
			return;
		}
		if (player == null) {
			this.placed = false;
			return;
		}
		if (player.isDeadOrDying()) {
			toggle();
			return;
		}
		boolean justHit = player.hurtTime > 0 && this.lastHurtTime == 0;
		this.lastHurtTime = player.hurtTime;
		if (this.placed && justHit && this.disableIfHit.get()) {
			toggle();
			return;
		}
		if (!this.placed || player.level() != this.level) {
			placeBehind(player);
		}

		this.previousPosition = this.position;
		if (this.orbit != null) {
			this.orbit.steer(mc);
			this.position = this.orbit.position(System.currentTimeMillis(), 1.0F);
			this.velocity = Vec3.ZERO;
			SmartCull.sync(mc);
			return;
		}
		Vec3 target = mc.screen == null ? inputDirection(mc.options).scale(blocksPerTick(mc.options)) : Vec3.ZERO;
		double response = 1.0 - this.smoothness.get() / 100.0 * 0.9;
		this.velocity = this.velocity.add(target.subtract(this.velocity).scale(response));
		this.position = this.position.add(this.velocity);
		SmartCull.sync(mc);
	}

	public void turn(double yawDelta, double pitchDelta) {
		if (this.orbit != null) {
			return;
		}
		this.yaw += (float) (yawDelta * TURN_SCALE);
		this.pitch = Mth.clamp(this.pitch + (float) (pitchDelta * TURN_SCALE), -90.0F, 90.0F);
	}

	public Vec3 position(float partialTick) {
		if (this.orbit != null) {
			return this.orbit.position(System.currentTimeMillis(), partialTick);
		}
		return this.previousPosition.lerp(this.position, partialTick);
	}

	public float yaw() {
		return this.orbit != null ? this.orbit.yaw(System.currentTimeMillis(), framePartial()) : this.yaw;
	}

	public float pitch() {
		return this.orbit != null ? this.orbit.pitch(System.currentTimeMillis(), framePartial()) : this.pitch;
	}

	private static float framePartial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
	}

	public double orbitRadius() {
		return this.orbit != null ? this.orbit.radius : -1.0;
	}

	public double orbitHeight() {
		return this.orbit != null ? this.orbit.height : -1.0;
	}

	public void place(Minecraft mc, Vec3 at, float yaw, float pitch) {
		if (mc.player == null) {
			return;
		}
		if (!isEnabled()) {
			setEnabled(true);
		}
		this.orbit = null;
		this.position = at;
		this.previousPosition = at;
		this.velocity = Vec3.ZERO;
		this.yaw = yaw;
		this.pitch = pitch;
		this.level = mc.player.level();
		this.lastHurtTime = mc.player.hurtTime;
		this.placed = true;
		this.controlled = true;
		SmartCull.sync(mc);
	}

	public void orbit(Minecraft mc, Vec3 center, double radius, double height, double seconds) {
		Orbit orbit = new Orbit(center, radius, height, seconds * 1000.0, System.currentTimeMillis());
		long now = System.currentTimeMillis();
		place(mc, orbit.position(now, 1.0F), orbit.yaw(now, 1.0F), orbit.pitch(now, 1.0F));
		this.orbit = orbit;
	}

	private static final class Orbit {
		private static final double STEP = 0.5;
		private static final double MIN_HEIGHT = 2.0;
		private static final double MAX_HEIGHT = 200.0;
		private static final double MAX_RADIUS = 128.0;

		private final Vec3 center;
		private final double periodMillis;
		private final long start;
		private double radius;
		private double height;
		private double previousRadius;
		private double previousHeight;

		Orbit(Vec3 center, double radius, double height, double periodMillis, long start) {
			this.center = center;
			this.radius = radius;
			this.height = height;
			this.previousRadius = radius;
			this.previousHeight = height;
			this.periodMillis = periodMillis;
			this.start = start;
		}

		void steer(Minecraft mc) {
			this.previousRadius = this.radius;
			this.previousHeight = this.height;
			if (mc.screen != null) {
				return;
			}
			Options options = mc.options;
			int up = (options.keyJump.isDown() ? 1 : 0) - (options.keyShift.isDown() ? 1 : 0);
			int out = (options.keyDown.isDown() ? 1 : 0) - (options.keyUp.isDown() ? 1 : 0);
			this.height = Mth.clamp(this.height + up * STEP, MIN_HEIGHT, MAX_HEIGHT);
			this.radius = Mth.clamp(this.radius + out * STEP, 0.0, MAX_RADIUS);
		}

		private double angle(long now) {
			return (now - this.start) / this.periodMillis * Math.PI * 2.0;
		}

		private double radius(float partial) {
			return Mth.lerp(partial, this.previousRadius, this.radius);
		}

		Vec3 position(long now, float partial) {
			double angle = angle(now);
			double radius = radius(partial);
			return this.center.add(Math.sin(angle) * radius, Mth.lerp(partial, this.previousHeight, this.height), Math.cos(angle) * radius);
		}

		float yaw(long now, float partial) {
			if (radius(partial) < 0.01) {
				return (float) Math.toDegrees(angle(now));
			}
			Vec3 to = this.center.subtract(position(now, partial));
			return (float) Math.toDegrees(Math.atan2(-to.x, to.z));
		}

		float pitch(long now, float partial) {
			if (radius(partial) < 0.01) {
				return 90.0F;
			}
			Vec3 to = this.center.subtract(position(now, partial));
			return (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
		}
	}

	private void placeBehind(LocalPlayer player) {
		this.yaw = player.getYRot();
		this.pitch = player.getXRot();
		Vec3 eye = player.getEyePosition();
		float yawRad = this.yaw * Mth.DEG_TO_RAD;
		Vec3 back = new Vec3(Mth.sin(yawRad), 0.0, -Mth.cos(yawRad));
		Vec3 wanted = eye.add(back.scale(START_DISTANCE));
		BlockHitResult hit = player.level().clip(new ClipContext(eye, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		Vec3 start = hit.getType() == HitResult.Type.MISS ? wanted : hit.getLocation().subtract(back.scale(WALL_MARGIN));

		this.position = start;
		this.previousPosition = start;
		this.velocity = Vec3.ZERO;
		this.level = player.level();
		this.lastHurtTime = player.hurtTime;
		this.placed = true;
	}

	private Vec3 inputDirection(Options options) {
		int forward = (options.keyUp.isDown() ? 1 : 0) - (options.keyDown.isDown() ? 1 : 0);
		int strafe = (options.keyLeft.isDown() ? 1 : 0) - (options.keyRight.isDown() ? 1 : 0);
		int vertical = (options.keyJump.isDown() ? 1 : 0) - (options.keyShift.isDown() ? 1 : 0);
		float yawRad = this.yaw * Mth.DEG_TO_RAD;
		Vec3 front = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad));
		Vec3 left = new Vec3(Mth.cos(yawRad), 0.0, Mth.sin(yawRad));
		Vec3 direction = front.scale(forward).add(left.scale(strafe)).add(0.0, vertical, 0.0);
		return direction.lengthSqr() > 0.0 ? direction.normalize() : Vec3.ZERO;
	}

	public void pick(Minecraft mc, float partialTick) {
		LocalPlayer player = mc.player;
		if (isActive() && this.controlled && player != null) {
			while (mc.options.keyAttack.consumeClick()) {
			}
			while (mc.options.keyUse.consumeClick()) {
			}
			mc.options.keyAttack.setDown(false);
			mc.options.keyUse.setDown(false);
			Vec3 eye = player.getEyePosition(partialTick);
			mc.crosshairPickEntity = null;
			mc.hitResult = BlockHitResult.miss(eye, Direction.UP, BlockPos.containing(eye));
			return;
		}
		if (!isActive() || !this.interact.get() || player == null || mc.level == null || mc.getCameraEntity() != player) {
			return;
		}
		Vec3 from = position(partialTick);
		Vec3 look = Vec3.directionFromRotation(this.pitch, this.yaw);
		double reach = Math.max(player.blockInteractionRange(), player.entityInteractionRange());
		Vec3 to = from.add(look.scale(from.distanceTo(player.getEyePosition(partialTick)) + reach + 1.0));
		BlockHitResult block = mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
		EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, from, end, new AABB(from, end).inflate(1.0),
				target -> target != player && !target.isSpectator() && target.isPickable() && player.isWithinEntityInteractionRange(target, 0.0),
				from.distanceToSqr(end));
		if (entity != null) {
			mc.hitResult = entity;
			mc.crosshairPickEntity = entity.getEntity();
			return;
		}
		mc.crosshairPickEntity = null;
		if (block.getType() == HitResult.Type.BLOCK && player.isWithinBlockInteractionRange(block.getBlockPos(), 0.0)) {
			mc.hitResult = block;
		} else {
			mc.hitResult = BlockHitResult.miss(end, Direction.getApproximateNearest(look), BlockPos.containing(end));
		}
	}

	private double blocksPerTick(Options options) {
		double perTick = this.speed.get() / 20.0;
		return options.keySprint.isDown() ? perTick * this.sprintBoost.get() : perTick;
	}
}
