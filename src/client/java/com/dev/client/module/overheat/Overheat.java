package com.dev.client.module.overheat;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

public class Overheat extends Module {
	private static final boolean ANIMATION_LIBRARY = FabricLoader.getInstance().isModLoaded("player_animation_library");
	private static final double EDGE_MARGIN = 0.3;

	private final HeaderSetting generalHeader = register(new HeaderSetting("General"));
	private final BooleanSetting animations = register(new BooleanSetting("Animations", false));
	private final BooleanSetting cameraEffects = register(new BooleanSetting("Camera Effects", true));
	private final BooleanSetting sounds = register(new BooleanSetting("Sounds", true));
	private final NumberSetting generalSpeed = register(new NumberSetting("General Speed", 1, 0.1, 3, 0.05, "x"));
	private final HeaderSetting movesHeader = register(new HeaderSetting("Moves"));
	private final BooleanSetting sliding = register(new BooleanSetting("Sliding", true));
	private final BooleanSetting wallRunning = register(new BooleanSetting("Wall Running", true));
	private final BooleanSetting dashing = register(new BooleanSetting("Dashing", true));
	private final HeaderSetting keysHeader = register(new HeaderSetting("Keys"));
	private final KeybindSetting dashKey = register(new KeybindSetting("Dash", GLFW.GLFW_KEY_R));
	private final KeybindSetting slideKey = register(new KeybindSetting("Slide", GLFW.GLFW_KEY_LEFT_CONTROL));
	private final HeaderSetting hudHeader = register(new HeaderSetting("HUD"));
	private final BooleanSetting dashLines = register(new BooleanSetting("Dash Lines", true));
	private final BooleanSetting diver = register(new BooleanSetting("Diver", true));
	private final BooleanSetting speedMeter = register(new BooleanSetting("Speed Meter", true));

	private final OverheatFx fx = new OverheatFx();
	private final OverheatSounds soundPlayer = new OverheatSounds(this);
	private final OverheatMotion motion = new OverheatMotion(this.fx, this.soundPlayer);
	private final SpeedMeter meter = new SpeedMeter();
	private boolean dashPressed;
	private boolean slidePressed;

	public Overheat() {
		super("OVERHEAT", Category.CLIENT, "OVERHEAT-style parkour: dash, air jump, wall run, slide and bhop, with the HUD, sounds and camera effects.");
		this.animations.activeWhen(() -> ANIMATION_LIBRARY);
		this.dashKey.activeWhen(this.dashing::get);
		this.slideKey.activeWhen(this.sliding::get);
		this.diver.activeWhen(this.dashing::get);
	}

	@Override
	protected void onEnable() {
		this.motion.reset();
		this.fx.reset();
		this.dashPressed = false;
		this.slidePressed = false;
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			this.soundPlayer.play(player, OverheatSounds.ABILITY_GAIN);
		}
	}

	@Override
	protected void onDisable() {
		LocalPlayer player = Minecraft.getInstance().player;
		this.motion.stop(player);
		this.soundPlayer.stopAll();
		if (player != null) {
			this.soundPlayer.play(player, OverheatSounds.ABILITY_REMOVE);
		}
		if (ANIMATION_LIBRARY) {
			OverheatArms.stop();
		}
	}

	public void onKeyPressed(int key) {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.screen != null || mc.player == null || key == KeybindSetting.NONE) {
			return;
		}
		if (key == this.dashKey.get()) {
			this.dashPressed = true;
		}
		if (key == this.slideKey.get()) {
			this.slidePressed = true;
		}
	}

	public void tick(Minecraft mc) {
		if (ANIMATION_LIBRARY) {
			OverheatArms.tick(mc, this);
		}
		LocalPlayer player = mc.player;
		this.fx.tickHud(isEnabled() && player != null);
		if (!isEnabled() || player == null || mc.level == null) {
			this.dashPressed = false;
			this.slidePressed = false;
			if (isEnabled()) {
				this.motion.stop(null);
				this.soundPlayer.stopAll();
			}
			return;
		}
		boolean slideHeld = this.slideKey.isBound() && InputConstants.isKeyDown(mc.getWindow(), this.slideKey.get());
		this.motion.tick(mc, player, this.dashPressed, this.slidePressed, slideHeld, this.dashing.get(), this.sliding.get(), this.wallRunning.get());
		this.dashPressed = false;
		this.slidePressed = false;
	}

	public boolean moveRelative(Entity entity, float amount, Vec3 input) {
		if (!isEnabled() || !this.motion.hasAirFrame()) {
			return false;
		}
		double lengthSqr = input.lengthSqr();
		if (lengthSqr < 1.0E-7) {
			return true;
		}
		Vec3 scaled = (lengthSqr > 1.0 ? input.normalize() : input).scale(amount);
		float yaw = this.motion.airFrameYaw() * Mth.DEG_TO_RAD;
		float sin = Mth.sin(yaw);
		float cos = Mth.cos(yaw);
		entity.setDeltaMovement(entity.getDeltaMovement().add(scaled.x * cos - scaled.z * sin, scaled.y, scaled.z * cos + scaled.x * sin));
		return true;
	}

	public Vec3 scaleMovement(Entity entity, Vec3 movement) {
		double factor = this.generalSpeed.get();
		if (!isEnabled() || factor == 1.0 || entity != Minecraft.getInstance().player) {
			return movement;
		}
		return new Vec3(movement.x * factor, movement.y, movement.z * factor);
	}

	public boolean isSliding() {
		return isEnabled() && this.motion.isSliding();
	}

	public Input input(Input keys) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (!isSliding() || keys.shift() || player == null || nearEdge(player)) {
			return keys;
		}
		return new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), keys.jump(), true, keys.sprint());
	}

	public float cameraEyeHeight(Entity entity) {
		if (entity == Minecraft.getInstance().player && isSliding()) {
			return entity.getEyeHeight(Pose.CROUCHING);
		}
		return entity.getEyeHeight();
	}

	private static boolean nearEdge(LocalPlayer player) {
		Vec3 velocity = player.getDeltaMovement();
		double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
		if (speed < 1.0E-4) {
			return false;
		}
		double reach = speed + EDGE_MARGIN;
		double dx = velocity.x / speed * reach;
		double dz = velocity.z / speed * reach;
		AABB box = player.getBoundingBox();
		AABB below = new AABB(box.minX + dx, box.minY - player.maxUpStep() - 1.0E-5, box.minZ + dz, box.maxX + dx, box.minY, box.maxZ + dz);
		return player.level().noCollision(player, below);
	}

	public float fovOffset() {
		return isEnabled() && this.cameraEffects.get() ? this.fx.fovOffset() : 0.0F;
	}

	public Quaternionf viewRotation(Camera camera) {
		Quaternionf rotation = camera.rotation();
		if (!isEnabled() || !this.cameraEffects.get()) {
			return rotation;
		}
		float roll = this.fx.viewRoll();
		float pitch = this.fx.pitchPunch();
		if (Math.abs(roll) < 0.01F && Math.abs(pitch) < 0.01F) {
			return rotation;
		}
		return new Quaternionf(rotation).rotateZ(roll * Mth.DEG_TO_RAD).rotateX(pitch * Mth.DEG_TO_RAD);
	}

	public void renderHud(GuiGraphics graphics, Minecraft mc) {
		float fade = this.fx.hudAlpha();
		if (mc.player == null || fade <= 0.001F) {
			return;
		}
		if (this.dashLines.get()) {
			DashHud.renderLines(graphics, this.fx, fade);
		}
		if (this.diver.get() && this.dashing.get()) {
			DashHud.renderDiver(graphics, this.fx, this.motion, fade);
		}
		if (this.speedMeter.get()) {
			this.meter.render(graphics, mc.player, this.fx, fade);
		}
	}

	boolean playsSounds() {
		return this.sounds.get();
	}

	boolean showsArms() {
		return this.animations.get();
	}

	boolean armsPlaying() {
		return ANIMATION_LIBRARY && isEnabled() && showsArms() && OverheatArms.isPlaying();
	}

	float viewRoll() {
		return this.cameraEffects.get() ? this.fx.viewRoll() : 0.0F;
	}

	OverheatFx fx() {
		return this.fx;
	}
}
