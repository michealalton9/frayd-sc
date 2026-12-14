package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public class HandView extends Module {
	private static final float PIVOT_X = 0.56F;
	private static final float PIVOT_Y = -0.52F;
	private static final float PIVOT_Z = -0.72F;
	private static final float SHIELD_DROP = 0.18F;
	private static final float SHIELD_BLOCK_DROP = 0.3F;
	private static final float FIRE_DROP = 0.3F;
	private static final double SWAY_PER_DEGREE_SECOND = 0.012;
	private static final double MAX_SWAY = 9.0;
	private static final double ROLL_PER_SPEED = 45.0;
	private static final double MAX_ROLL = 6.0;
	private static final double SMOOTH_RATE = 9.0;
	private static final double CRIT_CHARGE = 0.9;

	private final HeaderSetting mainHeader = register(new HeaderSetting("Main Hand"));
	private final NumberSetting mainX = register(position("Main X"));
	private final NumberSetting mainY = register(position("Main Y"));
	private final NumberSetting mainZ = register(position("Main Z"));
	private final NumberSetting mainScale = register(scale("Main Scale"));
	private final NumberSetting mainRotX = register(rotation("Main Rotation X"));
	private final NumberSetting mainRotY = register(rotation("Main Rotation Y"));
	private final NumberSetting mainRotZ = register(rotation("Main Rotation Z"));
	private final HeaderSetting offHeader = register(new HeaderSetting("Off Hand"));
	private final NumberSetting offX = register(position("Off X"));
	private final NumberSetting offY = register(position("Off Y"));
	private final NumberSetting offZ = register(position("Off Z"));
	private final NumberSetting offScale = register(scale("Off Scale"));
	private final NumberSetting offRotX = register(rotation("Off Rotation X"));
	private final NumberSetting offRotY = register(rotation("Off Rotation Y"));
	private final NumberSetting offRotZ = register(rotation("Off Rotation Z"));
	private final HeaderSetting extrasHeader = register(new HeaderSetting("Extras"));
	private final BooleanSetting lowShield = register(new BooleanSetting("Low Shield", false));
	private final BooleanSetting lowFire = register(new BooleanSetting("Low Fire", false));
	private final BooleanSetting noBob = register(new BooleanSetting("No Bob", false));
	private final NumberSetting swingSpeed = register(new NumberSetting("Swing Speed", 1, 0.25, 3, 0.05, "x"));
	private final BooleanSetting hideEmpty = register(new BooleanSetting("Hide Empty Hand", false));
	private final BooleanSetting hideOffhand = register(new BooleanSetting("Hide Offhand", false));
	private final BooleanSetting smoothMotion = register(new BooleanSetting("Smooth Motion", false));
	private final NumberSetting smoothStrength = register(new NumberSetting("Smooth Strength", 100, 10, 200, 5, "%"));
	private final BooleanSetting spinSword = register(new BooleanSetting("Spin Sword", false));
	private final HeaderSetting outlineHeader = register(new HeaderSetting("Outline"));
	private final BooleanSetting outline = register(new BooleanSetting("Arm Outline", false));
	private final ColorSetting outlineColor = register(new ColorSetting("Outline Color", 0xFFFFFFFF));
	private final NumberSetting outlineWidth = register(new NumberSetting("Outline Width", 1.5, 0.5, 5, 0.25, ""));
	private final BooleanSetting fill = register(new BooleanSetting("Arm Fill", false));
	private final ColorSetting fillColor = register(new ColorSetting("Fill Color", 0x5555CCFF));
	private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", false));
	private final NumberSetting rainbowSpeed = register(new NumberSetting("Rainbow Speed", 100, 10, 400, 10, "%"));
	private final BooleanSetting lasting = register(new BooleanSetting("Lasting Outline", false));
	private final ColorSetting lastingColor = register(new ColorSetting("Lasting Color", 0xAA88DDFF));
	private final NumberSetting lastingTime = register(new NumberSetting("Lasting Time", 1, 0.2, 3, 0.1, " s"));

	private long lastFrame;
	private float lastYaw;
	private float lastPitch;
	private boolean hasLast;
	private double swayYaw;
	private double swayPitch;
	private double swayRoll;
	private float spinStart = -1.0F;
	private float spinLength;

	public HandView() {
		super("HandView", Category.RENDER, "Changes your first-person hands: position, scale and rotation per hand, a lower shield and fire, no "
				+ "hand bob, swing speed, hiding hands, smoother movement, a sword spin on hit, and an outline, fill, rainbow and fading "
				+ "afterimage around your arm and what it holds.");
		this.smoothStrength.visibleWhen(this.smoothMotion::get);
		this.outlineColor.visibleWhen(this.outline::get);
		this.outlineWidth.visibleWhen(() -> this.outline.get() || this.lasting.get());
		this.fillColor.visibleWhen(this.fill::get);
		this.rainbowSpeed.visibleWhen(this.rainbow::get);
		this.lastingColor.visibleWhen(this.lasting::get);
		this.lastingTime.visibleWhen(this.lasting::get);
	}

	private static float f(NumberSetting setting) {
		return setting.get().floatValue();
	}

	private static NumberSetting position(String name) {
		return new NumberSetting(name, 0, -1, 1, 0.01, "");
	}

	private static NumberSetting scale(String name) {
		return new NumberSetting(name, 1, 0.1, 2, 0.05, "x");
	}

	private static NumberSetting rotation(String name) {
		return new NumberSetting(name, 0, -180, 180, 1, "°");
	}

	@Override
	protected void onDisable() {
		this.spinStart = -1.0F;
		this.hasLast = false;
	}

	public boolean hides(InteractionHand hand, ItemStack stack) {
		if (!isEnabled()) {
			return false;
		}
		if (hand == InteractionHand.OFF_HAND && this.hideOffhand.get()) {
			return true;
		}
		return hand == InteractionHand.MAIN_HAND && stack.isEmpty() && this.hideEmpty.get();
	}

	public float[] apply(PoseStack pose, AbstractClientPlayer player, InteractionHand hand, ItemStack stack, float attack, float equip, float partialTick) {
		if (!isEnabled()) {
			return new float[]{attack, equip};
		}
		boolean main = hand == InteractionHand.MAIN_HAND;
		HumanoidArm arm = main ? player.getMainArm() : player.getMainArm().getOpposite();
		float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
		pose.translate(f(main ? this.mainX : this.offX), f(main ? this.mainY : this.offY),
				f(main ? this.mainZ : this.offZ));
		if (this.lowShield.get() && stack.is(Items.SHIELD)) {
			boolean blocking = player.isUsingItem() && player.getUsedItemHand() == hand;
			pose.translate(0.0F, -(blocking ? SHIELD_BLOCK_DROP : SHIELD_DROP), 0.0F);
		}
		pose.translate(side * PIVOT_X, PIVOT_Y, PIVOT_Z);
		if (this.smoothMotion.get()) {
			pose.mulPose(Axis.YP.rotationDegrees((float) this.swayYaw));
			pose.mulPose(Axis.XP.rotationDegrees((float) this.swayPitch));
			pose.mulPose(Axis.ZP.rotationDegrees((float) this.swayRoll));
		}
		float spin = main ? spinProgress(player, partialTick) : -1.0F;
		if (spin >= 0.0F) {
			float eased = 1.0F - (float) Math.pow(1.0F - spin, 3.0);
			pose.mulPose(Axis.XP.rotationDegrees(-360.0F * eased));
			attack = 0.0F;
			equip = 0.0F;
		}
		pose.mulPose(Axis.XP.rotationDegrees(f(main ? this.mainRotX : this.offRotX)));
		pose.mulPose(Axis.YP.rotationDegrees(f(main ? this.mainRotY : this.offRotY)));
		pose.mulPose(Axis.ZP.rotationDegrees(f(main ? this.mainRotZ : this.offRotZ)));
		float size = f(main ? this.mainScale : this.offScale);
		pose.scale(size, size, size);
		pose.translate(-side * PIVOT_X, -PIVOT_Y, -PIVOT_Z);
		return new float[]{attack, equip};
	}

	private float spinProgress(AbstractClientPlayer player, float partialTick) {
		if (this.spinStart < 0.0F || !this.spinSword.get()) {
			return -1.0F;
		}
		float now = player.tickCount + partialTick;
		float progress = (now - this.spinStart) / this.spinLength;
		if (progress >= 1.0F || progress < 0.0F) {
			this.spinStart = -1.0F;
			return -1.0F;
		}
		return progress;
	}

	public void onAttack(LocalPlayer player, Entity target) {
		if (!isEnabled() || !this.spinSword.get() || target == null) {
			return;
		}
		if (!player.getMainHandItem().is(ItemTags.SWORDS)) {
			return;
		}
		float delay = player.getCurrentItemAttackStrengthDelay();
		this.spinLength = Math.max(2.0F, (float) (delay * CRIT_CHARGE) - 0.5F);
		this.spinStart = player.tickCount + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	public void startFrame(Minecraft mc) {
		LocalPlayer player = mc.player;
		long now = System.nanoTime();
		double seconds = this.lastFrame == 0L ? 0.0 : Math.min(0.1, (now - this.lastFrame) / 1.0E9);
		this.lastFrame = now;
		if (!isEnabled() || !this.smoothMotion.get() || player == null || seconds <= 0.0) {
			this.hasLast = false;
			this.swayYaw = 0.0;
			this.swayPitch = 0.0;
			this.swayRoll = 0.0;
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float yaw = player.getViewYRot(partialTick);
		float pitch = player.getViewXRot(partialTick);
		double strength = this.smoothStrength.get() / 100.0;
		double targetYaw = 0.0;
		double targetPitch = 0.0;
		if (this.hasLast) {
			targetYaw = Mth.clamp(-Mth.wrapDegrees(yaw - this.lastYaw) / seconds * SWAY_PER_DEGREE_SECOND * strength, -MAX_SWAY, MAX_SWAY);
			targetPitch = Mth.clamp((pitch - this.lastPitch) / seconds * SWAY_PER_DEGREE_SECOND * strength, -MAX_SWAY, MAX_SWAY);
		}
		this.lastYaw = yaw;
		this.lastPitch = pitch;
		this.hasLast = true;
		Vec3 motion = player.getDeltaMovement();
		Vec3 right = Vec3.directionFromRotation(0.0F, yaw + 90.0F);
		double strafe = motion.x * right.x + motion.z * right.z;
		double targetRoll = Mth.clamp(-strafe * ROLL_PER_SPEED * strength, -MAX_ROLL, MAX_ROLL);
		double blend = 1.0 - Math.exp(-SMOOTH_RATE * seconds);
		this.swayYaw += (targetYaw - this.swayYaw) * blend;
		this.swayPitch += (targetPitch - this.swayPitch) * blend;
		this.swayRoll += (targetRoll - this.swayRoll) * blend;
	}

	public int swingDuration(int original) {
		if (!isEnabled()) {
			return original;
		}
		return Math.max(1, Math.round((float) (original / this.swingSpeed.get())));
	}

	public boolean noBob() {
		return isEnabled() && this.noBob.get();
	}

	public float fireDrop() {
		return isEnabled() && this.lowFire.get() ? FIRE_DROP : 0.0F;
	}

	public boolean outlines() {
		return isEnabled() && (this.outline.get() || this.fill.get() || this.lasting.get());
	}

	public HandOutline.Look look() {
		return new HandOutline.Look(this.outline.get(), this.outlineColor.get(), f(this.outlineWidth), this.fill.get(), this.fillColor.get(),
				this.rainbow.get(), (float) (this.rainbowSpeed.get() / 100.0), this.lasting.get(), this.lastingColor.get(),
				f(this.lastingTime));
	}
}
