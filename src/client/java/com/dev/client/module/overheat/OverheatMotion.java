package com.dev.client.module.overheat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

final class OverheatMotion {
	private static final int DASH_DURATION = 3;
	private static final double DASH_LAUNCH = 0.8;
	private static final double DASH_MIN_LAUNCH = 0.45;
	private static final double DASH_DECAY = 0.94;
	static final int DASH_MAX_CHARGES = 2;
	private static final int DASH_RECHARGE_SINGLE = 20;
	private static final int DASH_RECHARGE_DOUBLE = 60;

	private static final double WALL_REACH = 0.1;
	private static final double WALL_ANIM_REACH = 0.4;
	private static final double WALL_CORNER_REACH = 0.55;
	private static final double WALL_PROBE_MIN_Y = 0.6;
	private static final int WALL_CLIMB_TICKS = 5;
	private static final double WALL_RUN_CLIMB = 0.06;
	private static final double WALL_RUN_SLIDE = -0.05;
	private static final double WALL_RUN_MIN_SPEED = 0.34;
	private static final double WALL_RUN_NERF = 0.10;
	private static final double WALL_DIR_MOMENTUM_MIN = 0.1;
	private static final double WALL_STICK = 0.05;
	private static final int WALL_REATTACH_COOLDOWN = 6;
	private static final double LOOK_AWAY_DOT = -Math.sin(Math.toRadians(55.0));
	private static final double LOOK_INTO_DOT = Math.cos(Math.toRadians(25.0));
	private static final double ATTACH_DOT = -0.25;
	private static final int WALL_MIN_HEIGHT = 2;

	private static final double WALL_JUMP_SPEED = 0.465;
	private static final double WALL_AWAY_WEIGHT = 1.0;
	private static final double WALL_CAM_WEIGHT = 0.8;
	private static final double WALL_UP_BIAS = 0.7;
	private static final double WALL_JUMP_MIN_UP = 0.42;

	private static final int MAX_AIR_JUMPS = 1;
	private static final double AIR_JUMP_POWER = 0.5;
	private static final int AIR_JUMP_RECHARGE_TICKS = 110;
	private static final double AIR_JUMP_GRAVITY_MULT = 0.95;

	private static final int SLIDE_DURATION = 61;
	private static final double SLIDE_MIN_LAUNCH = 0.55;
	private static final double SLIDE_LAUNCH_BOOST = 0.12;
	private static final double SLIDE_FRICTION = 0.99366;
	private static final double SLIDE_TURN_LERP = 0.4;
	private static final double SLIDE_TURN_MAX_LAT = 0.32;
	private static final double SLIDE_STACK_BOOST = 0.15;
	private static final int SLIDE_STACK_EASE_TICKS = 10;
	private static final int SLIDE_STACK_WINDOW = 5;
	private static final int SLIDE_QUEUE_TICKS = 20;
	private static final int SLIDE_MIN_TICKS = 4;
	private static final int SLIDE_COOLDOWN_TICKS = 5;
	private static final int SLIDE_JUMP_GRACE = 4;
	private static final double SLIDE_GROUND_BUFFER = 0.4;
	private static final float SLIDE_TILT_DEG = 4.6F;
	private static final double SLIDE_TILT_GAIN = 3.0;
	private static final double SLIDE_TILT_TURN_GAIN = 0.15;

	private static final float WALL_TILT_DEG = 7.0F;
	private static final float TILT_LERP = 0.35F;
	private static final float SLIDE_TILT_LERP = 0.15F;
	private static final float AIR_JUMP_PITCH_PUNCH = 6.0F;
	private static final float WALL_ATTACH_PITCH_PUNCH = 5.0F;
	private static final float WALL_ATTACH_ROLL_PUNCH = 7.0F;

	private static final double AIR_WISH_SPEED = 0.05;
	private static final double AIR_ACCEL = 0.045;
	private static final double AIR_DRAG_COMP = 1.0989;
	private static final double BHOP_IDLE_RETENTION = 0.95;
	private static final double BHOP_MIN_SPEED = 0.36;
	private static final double MAX_HORIZ_SPEED = 1.8;

	private final OverheatFx fx;
	private final OverheatSounds sounds;

	private int dashCharges = DASH_MAX_CHARGES;
	private int dashRecharge;
	private int dashRechargeTotal;
	private int dashTicks;
	private double dashSpeed;
	private Vec3 dashDir = Vec3.ZERO;

	private int airTicks;
	private int airJumpsUsed;
	private int airJumpRecharge;
	private boolean airJumpGravity;
	private Vec3 lastAirVel = Vec3.ZERO;
	private boolean airFrameActive;
	private float airFrameYaw;

	private boolean wallRunning;
	private int wallRunTicks;
	private int wallCooldown;
	private double wallRunSpeed;
	private Vec3 wallRunDir = Vec3.ZERO;
	private Direction wallDir;
	private boolean wallJumpedThisTick;

	private boolean sliding;
	private int slideTicks;
	private int slideAirTicks;
	private int slideQueued;
	private int slideCooldown;
	private int groundTicks;
	private double slideSpeed;
	private double slideBoostLeft;
	private Vec3 slideDir = Vec3.ZERO;
	private float slideHeading;
	private float slideTilt;
	private boolean slideRollEase;

	private boolean prevJumpHeld;
	private boolean prevMoveInput;
	private boolean prevGrounded = true;

	OverheatMotion(OverheatFx fx, OverheatSounds sounds) {
		this.fx = fx;
		this.sounds = sounds;
	}

	void reset() {
		this.dashCharges = DASH_MAX_CHARGES;
		this.dashRecharge = 0;
		this.dashRechargeTotal = 0;
		this.dashTicks = 0;
		this.airTicks = 0;
		this.airJumpsUsed = 0;
		this.airJumpRecharge = 0;
		this.airJumpGravity = false;
		this.lastAirVel = Vec3.ZERO;
		this.airFrameActive = false;
		this.wallRunning = false;
		this.wallRunTicks = 0;
		this.wallCooldown = 0;
		this.wallDir = null;
		this.sliding = false;
		this.slideTicks = 0;
		this.slideAirTicks = 0;
		this.slideQueued = 0;
		this.slideCooldown = 0;
		this.groundTicks = 0;
		this.slideRollEase = false;
		this.prevJumpHeld = false;
		this.prevMoveInput = false;
		this.prevGrounded = true;
	}

	boolean isSliding() {
		return this.sliding;
	}

	boolean hasAirFrame() {
		return this.airFrameActive;
	}

	float airFrameYaw() {
		return this.airFrameYaw;
	}

	int dashCharges() {
		return this.dashCharges;
	}

	float dashRechargeProgress() {
		if (this.dashRecharge <= 0 || this.dashRechargeTotal <= 0) {
			return 1.0F;
		}
		float elapsed = this.dashRechargeTotal - this.dashRecharge + OverheatFx.partialTick();
		return Mth.clamp(elapsed / this.dashRechargeTotal, 0.0F, 1.0F);
	}

	void tick(Minecraft mc, LocalPlayer p, boolean dashPressed, boolean slidePressed, boolean slideHeld, boolean canDash, boolean canSlide,
			boolean canWallRun) {
		if (this.dashRecharge > 0) {
			this.dashRecharge--;
			if (this.dashRecharge == 0) {
				this.dashCharges = DASH_MAX_CHARGES;
				this.sounds.play(p, OverheatSounds.RECHARGE);
			}
		}
		if (this.wallCooldown > 0) {
			this.wallCooldown--;
		}
		if (this.slideCooldown > 0) {
			this.slideCooldown--;
		}
		if (this.slideQueued > 0) {
			this.slideQueued--;
		}
		this.fx.tick(p, this.sliding);
		this.sounds.updateWallSlide(p, this.wallRunning);
		this.sounds.muteLoops();
		if (this.airJumpRecharge > 0) {
			this.airJumpRecharge--;
			if (this.airJumpRecharge == 0 && this.airJumpsUsed > 0) {
				this.airJumpsUsed = 0;
				this.sounds.play(p, OverheatSounds.AIR_JUMP_RECHARGE);
			}
		}

		boolean active = mc.screen == null && p.isAlive() && !p.isSpectator() && !p.getAbilities().flying && !p.isPassenger()
				&& !p.onClimbable() && !p.isInWater() && !p.isInLava();
		if (!active) {
			if (this.wallRunning) {
				endWall(p, false, 0);
			}
			if (this.sliding) {
				endSlide(p);
			}
			this.dashTicks = 0;
			this.airFrameActive = false;
			this.airJumpGravity = false;
			this.prevJumpHeld = false;
			this.slideRollEase = false;
			this.fx.tilt(0.0F, TILT_LERP);
			this.fx.setWallAnim(false);
			this.fx.updateWallAnchor(p, this.wallRunning);
			return;
		}

		if (!canSlide) {
			endSlide(p);
			this.slideTicks = 0;
			this.slideQueued = 0;
		}
		if (!canDash) {
			this.dashTicks = 0;
		}
		if (!canWallRun && this.wallRunning) {
			endWall(p, false, 0);
		}

		boolean grounded = p.onGround();
		boolean slideGround = grounded || nearGround(p, SLIDE_GROUND_BUFFER);
		boolean wasGrounded = this.prevGrounded;
		this.prevGrounded = grounded;
		boolean jumpHeld = mc.options.keyJump.isDown();
		boolean jumpPressed = jumpHeld && !this.prevJumpHeld;
		this.prevJumpHeld = jumpHeld;
		boolean sneaking = mc.options.keyShift.isDown();

		Vec2 move = p.input.getMoveVector();
		boolean moveInput = move.x != 0.0F || move.y != 0.0F;
		boolean movePressed = moveInput && !this.prevMoveInput;
		this.prevMoveInput = moveInput;

		if (grounded) {
			this.airFrameActive = false;
		} else if (!this.airFrameActive || movePressed) {
			snapAirFrame(p);
		}

		Vec3 vel = p.getDeltaMovement();
		double horizSpeed = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
		Vec3 wish = wishDir(p.getYRot(), move);

		if (grounded) {
			if (this.airJumpsUsed > 0) {
				this.sounds.play(p, OverheatSounds.AIR_JUMP_RECHARGE);
			}
			this.airJumpsUsed = 0;
			this.airJumpRecharge = 0;
			this.airJumpGravity = false;
			this.groundTicks = Math.min(this.groundTicks + 1, SLIDE_STACK_WINDOW + 1);
		} else {
			this.groundTicks = 0;
		}

		if (canSlide) {
			handleSlideInput(p, slidePressed, slideGround);
		}

		if (dashPressed && canDash) {
			startDash(p);
		}

		if (this.dashTicks > 0) {
			p.setDeltaMovement(this.dashDir.x * this.dashSpeed, this.dashDir.y * this.dashSpeed, this.dashDir.z * this.dashSpeed);
			p.resetFallDistance();
			this.dashSpeed *= DASH_DECAY;
			this.dashTicks--;
			if (this.wallRunning) {
				endWall(p, false, 0);
			}
			Vec3 cur = p.getDeltaMovement();
			this.lastAirVel = new Vec3(cur.x, 0, cur.z);
			this.fx.setWallAnim(false);
			this.fx.updateWallAnchor(p, this.wallRunning);
			clampHorizontal(p);
			return;
		}

		if (this.slideTicks > 0 && tickSlide(p, jumpPressed, slideHeld, slideGround)) {
			this.fx.setWallAnim(false);
			this.fx.updateWallAnchor(p, this.wallRunning);
			updateTilt(p, false);
			clampHorizontal(p);
			return;
		}

		this.wallJumpedThisTick = false;
		boolean wallRunningNow = canWallRun && handleWall(p, wish, jumpPressed, sneaking, grounded, horizSpeed);

		if (!wallRunningNow) {
			if (grounded) {
				if (this.airTicks > 0 && jumpHeld) {
					double keepSpeed = Math.sqrt(this.lastAirVel.x * this.lastAirVel.x + this.lastAirVel.z * this.lastAirVel.z);
					if (keepSpeed > BHOP_MIN_SPEED) {
						bhop(p, wish);
					}
				}
				this.airTicks = 0;
			} else {
				this.airTicks++;
				if (this.airJumpGravity) {
					Vec3 gv = p.getDeltaMovement();
					p.setDeltaMovement(gv.x, gv.y + (1.0 - AIR_JUMP_GRAVITY_MULT) * effectiveGravity(p), gv.z);
				}
				Vec3 av = p.getDeltaMovement();
				double airSpeed = Math.sqrt(av.x * av.x + av.z * av.z);
				if (airSpeed > BHOP_MIN_SPEED) {
					airAccelerate(p, this.airFrameActive ? wishDir(this.airFrameYaw, move) : wish);
					cancelAirDrag(p);
				}
				if (jumpPressed && !wasGrounded && !this.wallJumpedThisTick && this.airJumpsUsed < MAX_AIR_JUMPS) {
					Vec3 cur = p.getDeltaMovement();
					p.setDeltaMovement(cur.x, AIR_JUMP_POWER, cur.z);
					p.resetFallDistance();
					this.airJumpsUsed++;
					this.airJumpRecharge = AIR_JUMP_RECHARGE_TICKS;
					this.airJumpGravity = true;
					snapAirFrame(p);
					this.fx.addPitchPunch(AIR_JUMP_PITCH_PUNCH);
					this.sounds.play(p, OverheatSounds.AIR_JUMP);
				}
				Vec3 cur = p.getDeltaMovement();
				this.lastAirVel = new Vec3(cur.x, 0, cur.z);
			}
		} else {
			this.airTicks = 0;
		}

		this.fx.setWallAnim(wallRunningNow || canWallRun && wallAnimNearby(p, wish, grounded, sneaking, horizSpeed));
		this.fx.updateWallAnchor(p, this.wallRunning);
		updateTilt(p, wallRunningNow);
		clampHorizontal(p);
	}

	void stop(LocalPlayer player) {
		if (player != null) {
			if (this.wallRunning) {
				endWall(player, false, 0);
			}
			if (this.sliding) {
				endSlide(player);
			}
		}
		this.wallRunning = false;
		this.sliding = false;
		this.slideTicks = 0;
		this.airFrameActive = false;
	}

	private void snapAirFrame(LocalPlayer p) {
		this.airFrameYaw = p.getYRot();
		this.airFrameActive = true;
	}

	private boolean wallAnimNearby(LocalPlayer p, Vec3 wish, boolean grounded, boolean sneaking, double horizSpeed) {
		if (grounded || sneaking || this.wallCooldown > 0) {
			return false;
		}
		if (wish.lengthSqr() <= 1.0e-6 && horizSpeed <= 0.12) {
			return false;
		}
		Vec3 aim = wish.lengthSqr() > 1.0e-6 ? wish : horizLook(p);
		Direction d = findWall(p, aim, WALL_ANIM_REACH);
		if (d == null) {
			return false;
		}
		Vec3 look = horizLook(p);
		if (look.x * d.getStepX() + look.z * d.getStepZ() > LOOK_INTO_DOT) {
			return false;
		}
		this.fx.setWallSide(look.x * d.getStepZ() - look.z * d.getStepX() >= 0);
		return true;
	}

	private void updateTilt(LocalPlayer p, boolean wallRunningNow) {
		float target = 0.0F;
		float lerp = TILT_LERP;
		if (wallRunningNow && this.wallDir != null) {
			Vec3 look = horizLook(p);
			double side = look.x * this.wallDir.getStepZ() - look.z * this.wallDir.getStepX();
			this.fx.setWallSide(side >= 0);
			target = side >= 0 ? WALL_TILT_DEG : -WALL_TILT_DEG;
			this.slideRollEase = false;
		} else if (this.sliding) {
			target = this.slideTilt;
			lerp = SLIDE_TILT_LERP;
			this.slideRollEase = true;
		} else if (this.slideRollEase) {
			lerp = SLIDE_TILT_LERP;
			if (Math.abs(this.fx.currentRoll()) < 0.01F) {
				this.slideRollEase = false;
			}
		}
		this.fx.tilt(target, lerp);
	}

	private void startDash(LocalPlayer p) {
		if (this.dashTicks > 0 || this.dashCharges <= 0) {
			return;
		}
		if (this.sliding) {
			endSlide(p);
		}
		Vec2 input = p.input.getMoveVector();
		Vec3 move = wishDir(p.getYRot(), input);
		Vec3 dir;
		if (move.lengthSqr() > 1.0e-6) {
			boolean holdingBack = input.y < 0.0F;
			boolean pureForward = input.y > 0.0F && input.x == 0.0F;
			if (holdingBack) {
				double pitchRad = p.getXRot() * (Math.PI / 180.0);
				dir = new Vec3(move.x * Math.cos(pitchRad), Math.sin(pitchRad), move.z * Math.cos(pitchRad));
			} else if (pureForward && p.getXRot() <= 0.0F) {
				dir = p.getLookAngle();
			} else {
				dir = move;
			}
		} else {
			dir = p.getXRot() > 0.0F ? horizLook(p) : p.getLookAngle();
		}
		double len = dir.length();
		this.dashDir = len > 1.0e-6 ? dir.scale(1.0 / len) : new Vec3(0, 0, 1);
		Vec3 vel = p.getDeltaMovement();
		double speed = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
		this.dashSpeed = Math.max(speed + DASH_LAUNCH, DASH_MIN_LAUNCH);
		this.dashTicks = DASH_DURATION;
		snapAirFrame(p);
		this.fx.addDashFx();
		this.dashCharges--;
		if (this.dashCharges == 0) {
			this.dashRecharge = DASH_RECHARGE_DOUBLE;
			this.dashRechargeTotal = DASH_RECHARGE_DOUBLE;
		} else if (this.dashRecharge == 0) {
			this.dashRecharge = DASH_RECHARGE_SINGLE;
			this.dashRechargeTotal = DASH_RECHARGE_SINGLE;
		}
		this.sounds.play(p, OverheatSounds.DASH);
	}

	private static boolean nearGround(LocalPlayer p, double buffer) {
		if (p.getDeltaMovement().y > 0.0) {
			return false;
		}
		AABB box = p.getBoundingBox();
		AABB probe = new AABB(box.minX, box.minY - buffer, box.minZ, box.maxX, box.minY, box.maxZ).deflate(1.0e-3, 0.0, 1.0e-3);
		return !p.level().noCollision(p, probe);
	}

	private void handleSlideInput(LocalPlayer p, boolean slidePressed, boolean grounded) {
		if (slidePressed && this.slideTicks == 0) {
			if (grounded) {
				if (this.slideCooldown == 0) {
					startSlide(p, this.groundTicks <= SLIDE_STACK_WINDOW);
				}
			} else {
				this.slideQueued = SLIDE_QUEUE_TICKS;
			}
		}
		if (this.slideTicks == 0 && this.slideQueued > 0 && grounded && this.slideCooldown == 0) {
			this.slideQueued = 0;
			startSlide(p, true);
		}
	}

	private void startSlide(LocalPlayer p, boolean landingStack) {
		Vec3 vel = p.getDeltaMovement();
		double speed = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
		this.slideDir = slideTarget(p, slideWish(p));
		this.slideHeading = headingOf(this.slideDir);
		this.slideTilt = 0.0F;
		this.slideSpeed = Math.min(Math.max(speed + SLIDE_LAUNCH_BOOST, SLIDE_MIN_LAUNCH), MAX_HORIZ_SPEED);
		this.slideBoostLeft = landingStack ? SLIDE_STACK_BOOST : 0.0;
		this.slideTicks = SLIDE_DURATION;
		this.slideAirTicks = 0;
		this.sliding = true;
		if (this.wallRunning) {
			endWall(p, false, 0);
		}
		this.sounds.play(p, OverheatSounds.SLIDE_START);
		this.sounds.startSlide(p);
	}

	private static Vec3 slideWish(LocalPlayer p) {
		return wishDir(p.getYRot(), p.input.getMoveVector());
	}

	private static Vec3 slideTarget(LocalPlayer p, Vec3 wish) {
		return wish.lengthSqr() > 1.0e-6 ? wish : horizLook(p);
	}

	private static float headingOf(Vec3 dir) {
		return (float) (Math.atan2(-dir.x, dir.z) * (180.0 / Math.PI));
	}

	private static Vec3 limitTurn(Vec3 from, Vec3 to, double speed) {
		double cos = from.x * to.x + from.z * to.z;
		double sin = from.x * to.z - from.z * to.x;
		double angle = Math.atan2(sin, cos);
		double max = SLIDE_TURN_MAX_LAT / Math.max(speed, 1.0e-4);
		if (Math.abs(angle) <= max) {
			return to;
		}
		double a = Math.copySign(max, angle);
		double c = Math.cos(a);
		double s = Math.sin(a);
		return new Vec3(from.x * c - from.z * s, 0, from.x * s + from.z * c);
	}

	private void updateSlideTilt(Vec3 wish, Vec3 look) {
		float heading = headingOf(this.slideDir);
		double turn = -Mth.wrapDegrees(heading - this.slideHeading);
		this.slideHeading = heading;
		double strafe = wish.lengthSqr() > 1.0e-6 ? look.z * wish.x - look.x * wish.z : 0.0;
		this.slideTilt = (float) (Math.tanh(strafe * SLIDE_TILT_GAIN + turn * SLIDE_TILT_TURN_GAIN) * SLIDE_TILT_DEG);
	}

	private boolean tickSlide(LocalPlayer p, boolean jumpPressed, boolean slideHeld, boolean grounded) {
		if (jumpPressed) {
			if (this.slideAirTicks <= SLIDE_JUMP_GRACE) {
				slideJump(p);
				return true;
			}
			endSlide(p);
			return false;
		}
		if (!slideHeld && SLIDE_DURATION - this.slideTicks >= SLIDE_MIN_TICKS) {
			endSlide(p);
			return true;
		}
		if (grounded) {
			this.slideAirTicks = 0;
		} else if (this.slideAirTicks <= SLIDE_JUMP_GRACE) {
			this.slideAirTicks++;
		}
		this.slideTicks--;
		Vec3 wish = slideWish(p);
		Vec3 look = horizLook(p);
		Vec3 target = slideTarget(p, wish);
		double tx = this.slideDir.x + (target.x - this.slideDir.x) * SLIDE_TURN_LERP;
		double tz = this.slideDir.z + (target.z - this.slideDir.z) * SLIDE_TURN_LERP;
		double tlen = Math.sqrt(tx * tx + tz * tz);
		Vec3 next = tlen > 1.0e-6 ? new Vec3(tx / tlen, 0, tz / tlen) : target;
		this.slideDir = limitTurn(this.slideDir, next, this.slideSpeed);
		updateSlideTilt(wish, look);
		this.slideSpeed *= SLIDE_FRICTION;
		if (this.slideBoostLeft > 0) {
			double step = Math.min(this.slideBoostLeft, SLIDE_STACK_BOOST / SLIDE_STACK_EASE_TICKS);
			this.slideSpeed += step;
			this.slideBoostLeft -= step;
		}
		this.slideSpeed = Math.min(this.slideSpeed, MAX_HORIZ_SPEED);
		Vec3 vel = p.getDeltaMovement();
		p.setDeltaMovement(this.slideDir.x * this.slideSpeed, vel.y, this.slideDir.z * this.slideSpeed);
		if (this.slideTicks == 0) {
			if (wish.lengthSqr() > 1.0e-6) {
				this.slideTicks = 1;
				this.sounds.loopSlide(p);
			} else {
				endSlide(p);
			}
		}
		return true;
	}

	private void slideJump(LocalPlayer p) {
		double speed = this.slideSpeed;
		Vec3 look = horizLook(p);
		endSlide(p);
		p.jumpFromGround();
		double x = look.x * speed;
		double z = look.z * speed;
		p.setDeltaMovement(x, p.getDeltaMovement().y, z);
		p.resetFallDistance();
		this.lastAirVel = new Vec3(x, 0, z);
		snapAirFrame(p);
	}

	private void endSlide(LocalPlayer p) {
		if (!this.sliding) {
			return;
		}
		this.slideTicks = 0;
		this.slideAirTicks = 0;
		this.slideBoostLeft = 0;
		this.sliding = false;
		this.slideCooldown = SLIDE_COOLDOWN_TICKS;
		this.sounds.play(p, OverheatSounds.SLIDE_END);
		this.sounds.stopSlide();
	}

	private boolean handleWall(LocalPlayer p, Vec3 wish, boolean jumpPressed, boolean sneaking, boolean grounded, double horizSpeed) {
		if (this.wallRunning) {
			tryCornerTransition(p);
			boolean valid = wallPresent(p, this.wallDir, WALL_REACH);
			Vec3 look = horizLook(p);
			double facing = look.x * this.wallDir.getStepX() + look.z * this.wallDir.getStepZ();
			boolean lookingAway = facing < LOOK_AWAY_DOT;
			if (jumpPressed) {
				endWall(p, true, 1.0);
				this.wallCooldown = WALL_REATTACH_COOLDOWN;
				this.wallJumpedThisTick = true;
				snapAirFrame(p);
				return false;
			}
			if (grounded || sneaking || !valid || lookingAway) {
				endWall(p, false, 0);
				return false;
			}
			this.wallRunTicks++;
			applyWallMotion(p);
			return true;
		}
		if (grounded || sneaking || this.wallCooldown > 0) {
			return false;
		}
		if (wish.lengthSqr() <= 1.0e-6 && horizSpeed <= 0.12) {
			return false;
		}
		Vec3 aim = wish.lengthSqr() > 1.0e-6 ? wish : horizLook(p);
		Direction d = findWall(p, aim, WALL_REACH);
		if (d == null) {
			return false;
		}
		Vec3 attachLook = horizLook(p);
		if (attachLook.x * d.getStepX() + attachLook.z * d.getStepZ() > LOOK_INTO_DOT) {
			return false;
		}
		this.wallRunning = true;
		this.wallRunTicks = 1;
		this.wallDir = d;
		this.wallRunSpeed = Math.max(horizSpeed * (1.0 - WALL_RUN_NERF), WALL_RUN_MIN_SPEED);
		this.wallRunDir = chooseWallDir(p, wish);
		updateAnchorYaw();
		this.sounds.play(p, OverheatSounds.WALL_ATTACH);
		double grabSide = attachLook.x * this.wallDir.getStepZ() - attachLook.z * this.wallDir.getStepX();
		this.fx.setWallSide(grabSide >= 0);
		this.fx.addRollPunch(grabSide >= 0 ? WALL_ATTACH_ROLL_PUNCH : -WALL_ATTACH_ROLL_PUNCH);
		this.fx.addPitchPunch(WALL_ATTACH_PITCH_PUNCH);
		applyWallMotion(p);
		return true;
	}

	private Vec3 chooseWallDir(LocalPlayer p, Vec3 wish) {
		double nx = this.wallDir.getStepX();
		double nz = this.wallDir.getStepZ();
		Vec3 v = p.getDeltaMovement();
		double comp = v.x * nx + v.z * nz;
		double ax = v.x - comp * nx;
		double az = v.z - comp * nz;
		double mag = Math.sqrt(ax * ax + az * az);
		if (mag > WALL_DIR_MOMENTUM_MIN) {
			return new Vec3(ax / mag, 0, az / mag);
		}
		Vec3 look = projectOntoWall(horizLook(p), nx, nz);
		if (look.lengthSqr() > 1.0e-6) {
			return look;
		}
		Vec3 w = projectOntoWall(wish, nx, nz);
		if (w.lengthSqr() > 1.0e-6) {
			return w;
		}
		return new Vec3(-nz, 0, nx);
	}

	private void applyWallMotion(LocalPlayer p) {
		double nx = this.wallDir.getStepX();
		double nz = this.wallDir.getStepZ();
		double ax = this.wallRunDir.x * this.wallRunSpeed + nx * WALL_STICK;
		double az = this.wallRunDir.z * this.wallRunSpeed + nz * WALL_STICK;
		double y = this.wallRunTicks <= WALL_CLIMB_TICKS ? WALL_RUN_CLIMB : WALL_RUN_SLIDE;
		p.setDeltaMovement(ax, y, az);
		p.resetFallDistance();
	}

	private void tryCornerTransition(LocalPlayer p) {
		Direction travel = travelDirection();
		if (travel == null || travel == this.wallDir || travel == this.wallDir.getOpposite()) {
			return;
		}
		if (wallPresent(p, travel, WALL_CORNER_REACH)) {
			Direction old = this.wallDir;
			this.wallDir = travel;
			this.wallRunDir = new Vec3(-old.getStepX(), 0, -old.getStepZ());
			updateAnchorYaw();
		}
	}

	private void updateAnchorYaw() {
		Direction travel = travelDirection();
		if (travel != null) {
			this.fx.setWallAnchorYaw(travel.toYRot());
		}
	}

	private Direction travelDirection() {
		if (Math.abs(this.wallRunDir.x) > Math.abs(this.wallRunDir.z)) {
			return this.wallRunDir.x > 0 ? Direction.EAST : Direction.WEST;
		}
		if (this.wallRunDir.z != 0) {
			return this.wallRunDir.z > 0 ? Direction.SOUTH : Direction.NORTH;
		}
		return null;
	}

	private void endWall(LocalPlayer p, boolean jumpOff, double forceScale) {
		if (jumpOff && this.wallDir != null) {
			double nx = this.wallDir.getStepX();
			double nz = this.wallDir.getStepZ();
			Vec3 look = p.getLookAngle();
			double dx = -nx * WALL_AWAY_WEIGHT + look.x * WALL_CAM_WEIGHT;
			double dz = -nz * WALL_AWAY_WEIGHT + look.z * WALL_CAM_WEIGHT;
			double dy = Math.max(look.y, 0.0) * WALL_CAM_WEIGHT + WALL_UP_BIAS;
			double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (len > 1.0e-6) {
				dx /= len;
				dy /= len;
				dz /= len;
			}
			double power = WALL_JUMP_SPEED * forceScale;
			Vec3 cur = p.getDeltaMovement();
			double newY = Math.max(Math.max(cur.y, 0.0) + dy * power, WALL_JUMP_MIN_UP);
			double newX = cur.x + dx * power;
			double newZ = cur.z + dz * power;
			p.setDeltaMovement(newX, newY, newZ);
			p.resetFallDistance();
			this.lastAirVel = new Vec3(newX, 0, newZ);
		}
		if (this.wallRunning) {
			this.sounds.play(p, OverheatSounds.WALL_LET_GO);
		}
		this.wallRunning = false;
		this.wallRunTicks = 0;
		this.wallDir = null;
	}

	private boolean wallPresent(LocalPlayer p, Direction d, double reach) {
		return d != null && !p.level().noCollision(p, wallProbe(p, d, reach)) && wallTallEnough(p, d);
	}

	private Direction findWall(LocalPlayer p, Vec3 aim, double reach) {
		Direction best = null;
		double bestDot = ATTACH_DOT;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (p.level().noCollision(p, wallProbe(p, d, reach)) || !wallTallEnough(p, d)) {
				continue;
			}
			double dot = d.getStepX() * aim.x + d.getStepZ() * aim.z;
			if (dot > bestDot) {
				bestDot = dot;
				best = d;
			}
		}
		return best;
	}

	private static AABB wallProbe(LocalPlayer p, Direction d, double reach) {
		AABB box = p.getBoundingBox();
		AABB upper = new AABB(box.minX, box.minY + WALL_PROBE_MIN_Y, box.minZ, box.maxX, box.maxY, box.maxZ);
		return upper.move(d.getStepX() * reach, 0, d.getStepZ() * reach);
	}

	private static boolean wallTallEnough(LocalPlayer p, Direction d) {
		Level level = p.level();
		double off = p.getBbWidth() / 2.0 + 0.1;
		double bx = p.getX() + d.getStepX() * off;
		double bz = p.getZ() + d.getStepZ() * off;
		BlockPos feet = BlockPos.containing(bx, p.getBoundingBox().minY + 0.1, bz);
		for (int i = 0; i < WALL_MIN_HEIGHT; i++) {
			BlockPos at = feet.above(i);
			if (level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	private void bhop(LocalPlayer p, Vec3 wish) {
		Vec3 keep = this.lastAirVel;
		if (wish.lengthSqr() < 1.0e-6) {
			keep = keep.scale(BHOP_IDLE_RETENTION);
		}
		p.jumpFromGround();
		Vec3 jv = p.getDeltaMovement();
		double keepSpeed = Math.sqrt(keep.x * keep.x + keep.z * keep.z);
		double jvSpeed = Math.sqrt(jv.x * jv.x + jv.z * jv.z);
		if (keepSpeed > jvSpeed && keepSpeed > 1.0e-4) {
			p.setDeltaMovement(keep.x, jv.y, keep.z);
		}
		p.resetFallDistance();
	}

	private static double effectiveGravity(LocalPlayer p) {
		double g = p.getGravity();
		if (p.getDeltaMovement().y <= 0.0 && p.hasEffect(MobEffects.SLOW_FALLING)) {
			return Math.min(g, 0.01);
		}
		return g;
	}

	private static void airAccelerate(LocalPlayer p, Vec3 wish) {
		if (wish.lengthSqr() < 1.0e-6) {
			return;
		}
		Vec3 vel = p.getDeltaMovement();
		double addSpeed = AIR_WISH_SPEED - (vel.x * wish.x + vel.z * wish.z);
		if (addSpeed <= 0) {
			return;
		}
		double accel = Math.min(AIR_ACCEL, addSpeed);
		p.setDeltaMovement(vel.x + wish.x * accel, vel.y, vel.z + wish.z * accel);
	}

	private static void cancelAirDrag(LocalPlayer p) {
		Vec3 vel = p.getDeltaMovement();
		double speed = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
		if (speed < 1.0e-4 || speed >= MAX_HORIZ_SPEED) {
			return;
		}
		double f = Math.min(speed * AIR_DRAG_COMP, MAX_HORIZ_SPEED) / speed;
		p.setDeltaMovement(vel.x * f, vel.y, vel.z * f);
	}

	private static void clampHorizontal(LocalPlayer p) {
		Vec3 vel = p.getDeltaMovement();
		double speed = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
		if (speed > MAX_HORIZ_SPEED) {
			double f = MAX_HORIZ_SPEED / speed;
			p.setDeltaMovement(vel.x * f, vel.y, vel.z * f);
		}
	}

	static Vec3 wishDir(float yawDeg, Vec2 move) {
		float left = move.x;
		float forward = move.y;
		if (left == 0.0F && forward == 0.0F) {
			return Vec3.ZERO;
		}
		float rad = yawDeg * Mth.DEG_TO_RAD;
		float sin = Mth.sin(rad);
		float cos = Mth.cos(rad);
		double x = left * cos - forward * sin;
		double z = forward * cos + left * sin;
		double len = Math.sqrt(x * x + z * z);
		if (len < 1.0e-6) {
			return Vec3.ZERO;
		}
		return new Vec3(x / len, 0, z / len);
	}

	private static Vec3 projectOntoWall(Vec3 v, double nx, double nz) {
		double comp = v.x * nx + v.z * nz;
		double rx = v.x - comp * nx;
		double rz = v.z - comp * nz;
		double len = Math.sqrt(rx * rx + rz * rz);
		if (len < 1.0e-6) {
			return Vec3.ZERO;
		}
		return new Vec3(rx / len, 0, rz / len);
	}

	private static Vec3 horizLook(LocalPlayer p) {
		Vec3 look = p.getLookAngle();
		double len = Math.sqrt(look.x * look.x + look.z * look.z);
		if (len < 1.0e-6) {
			return new Vec3(0, 0, 1);
		}
		return new Vec3(look.x / len, 0, look.z / len);
	}
}
