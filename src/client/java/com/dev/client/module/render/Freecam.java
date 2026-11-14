package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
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

	private boolean placed;
	private boolean cullingOff;
	private boolean savedSmartCull;
	private Level level;
	private Vec3 position = Vec3.ZERO;
	private Vec3 previousPosition = Vec3.ZERO;
	private Vec3 velocity = Vec3.ZERO;
	private float yaw;
	private float pitch;
	private int lastHurtTime;

	public Freecam() {
		super("Freecam", Category.RENDER, "Fly the camera around freely while your player stays put.");
	}

	@Override
	protected void onEnable() {
		this.placed = false;
	}

	@Override
	protected void onDisable() {
		this.placed = false;
		syncCulling(Minecraft.getInstance());
	}

	public boolean isActive() {
		return isEnabled() && this.placed;
	}

	public void tick(Minecraft mc) {
		syncCulling(mc);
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
		Vec3 target = mc.screen == null ? inputDirection(mc.options).scale(blocksPerTick(mc.options)) : Vec3.ZERO;
		double response = 1.0 - this.smoothness.get() / 100.0 * 0.9;
		this.velocity = this.velocity.add(target.subtract(this.velocity).scale(response));
		this.position = this.position.add(this.velocity);
		syncCulling(mc);
	}

	private void syncCulling(Minecraft mc) {
		boolean off = isActive();
		if (off == this.cullingOff) {
			return;
		}
		if (off) {
			this.savedSmartCull = mc.smartCull;
			mc.smartCull = false;
		} else {
			mc.smartCull = this.savedSmartCull;
		}
		this.cullingOff = off;
		mc.levelRenderer.needsUpdate();
	}

	public void turn(double yawDelta, double pitchDelta) {
		this.yaw += (float) (yawDelta * TURN_SCALE);
		this.pitch = Mth.clamp(this.pitch + (float) (pitchDelta * TURN_SCALE), -90.0F, 90.0F);
	}

	public Vec3 position(float partialTick) {
		return this.previousPosition.lerp(this.position, partialTick);
	}

	public float yaw() {
		return this.yaw;
	}

	public float pitch() {
		return this.pitch;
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

	private double blocksPerTick(Options options) {
		double perTick = this.speed.get() / 20.0;
		return options.keySprint.isDown() ? perTick * this.sprintBoost.get() : perTick;
	}
}
