package com.dev.client.module.combat;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.AutoJump;
import com.dev.client.module.other.NotMyFriendlies;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

public class AutoAttack extends Module {
	private static final double SHIELD_OVERHEAD_RADIUS = 0.5;
	private static final float CRIT_CHARGE = 0.9F;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.WEAPON));
	private final BooleanSetting alwaysHit = register(new BooleanSetting("Always Hit", false));
	private final EnumSetting<Delay> delay = register(new EnumSetting<>("Delay", Delay.ITEM_DELAY));
	private final BooleanSetting str = register(new BooleanSetting("STR", true));
	private final NumberSetting strMin = register(new NumberSetting("STR Min", 1, 1, 3, 1, " ticks"));
	private final NumberSetting strMax = register(new NumberSetting("STR Max", 3, 1, 3, 1, " ticks"));
	private final NumberSetting minCps = register(new NumberSetting("Min CPS", 5.5, 1, 20, 0.5, " CPS"));
	private final NumberSetting maxCps = register(new NumberSetting("Max CPS", 6.5, 1, 20, 0.5, " CPS"));
	private final BooleanSetting critsOnly = register(new BooleanSetting("Crits Only", false));
	private final EnumSetting<ShieldMode> shieldMode = register(new EnumSetting<>("Shield Mode", ShieldMode.IGNORE));
	private final NumberSetting breakDelay = register(new NumberSetting("Break Delay", 3, 0, 10, 1, " ticks"));
	private final NumberSetting swapBackDelay = register(new NumberSetting("Swap Back Delay", 3, 0, 10, 1, " ticks"));
	private final BooleanSetting maceDive = register(new BooleanSetting("Mace Dive", true));
	private final NumberSetting prepRange = register(new NumberSetting("Prep Range", 20, 10, 30, 1, " blocks"));
	private final BooleanSetting safeMode = register(new BooleanSetting("Safe Mode", true));
	private final NumberSetting smashDelay = register(new NumberSetting("Smash Delay", 5, 4, 10, 1, " ticks"));
	private final NumberSetting mistakeChance = register(new NumberSetting("Mistake Chance", 12, 0, 25, 1, "%"));

	private final MaceDive dive = new MaceDive();
	private final Random random = new Random();
	private int strWait = -1;
	private int rechargedTick;
	private long nextClickNanos;

	private BreakState state = BreakState.IDLE;
	private int timer;
	private int axeSlot = Hotbar.NOT_FOUND;
	private int returnSlot = Hotbar.NOT_FOUND;

	public AutoAttack() {
		super("AutoAttack", Category.COMBAT, "Clicks for you whenever your crosshair is on a player or monster, with human-like timing.");
		this.strMin.visibleWhen(() -> this.delay.get() == Delay.ITEM_DELAY && this.str.get());
		this.strMax.visibleWhen(() -> this.delay.get() == Delay.ITEM_DELAY && this.str.get());
		this.minCps.visibleWhen(() -> this.delay.get() == Delay.NO_DELAY && this.str.get());
		this.minCps.displayAs(cps -> String.format("%.1f CPS", cps));
		this.maxCps.displayAs(cps -> String.format("%.1f CPS", cps));
		this.maxCps.visibleWhen(() -> this.delay.get() == Delay.NO_DELAY && this.str.get());
		this.breakDelay.visibleWhen(() -> this.shieldMode.get() == ShieldMode.BREAK);
		this.swapBackDelay.visibleWhen(() -> this.shieldMode.get() == ShieldMode.BREAK);
		this.prepRange.visibleWhen(this.maceDive::get);
		this.safeMode.visibleWhen(this.maceDive::get);
		this.smashDelay.visibleWhen(() -> this.maceDive.get() && this.safeMode.get());
		this.mistakeChance.visibleWhen(() -> this.maceDive.get() && this.safeMode.get());
	}

	@Override
	protected void onDisable() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && this.state != BreakState.IDLE) {
			restoreSlot(player);
		}
		resetBreak();
		this.dive.reset();
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			resetBreak();
			this.dive.reset();
			return;
		}
		if (!isEnabled() || mc.level == null || mc.gameMode == null || mc.screen != null) {
			return;
		}
		if (player.isSpectator() || player.isUsingItem()) {
			return;
		}
		HitResult saved = mc.hitResult;
		EntityHitResult forced = this.alwaysHit.get() ? forcedHit(mc, player) : null;
		if (forced == null) {
			run(mc, player);
			return;
		}
		mc.hitResult = forced;
		try {
			run(mc, player);
		} finally {
			mc.hitResult = saved;
		}
	}

	private static EntityHitResult forcedHit(Minecraft mc, LocalPlayer player) {
		if (mc.hitResult instanceof EntityHitResult hit && isTarget(player, hit.getEntity())) {
			return null;
		}
		Vec3 eyes = player.getEyePosition();
		double range = player.entityInteractionRange() + 1.0;
		LivingEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (LivingEntity entity : mc.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
				e -> e != player && isTarget(player, e) && player.isWithinEntityInteractionRange(e, 0.0))) {
			double distance = entity.getBoundingBox().distanceToSqr(eyes);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = entity;
			}
		}
		if (best == null) {
			return null;
		}
		AABB box = best.getBoundingBox();
		Vec3 point = new Vec3(Mth.clamp(eyes.x, box.minX, box.maxX), Mth.clamp(eyes.y, box.minY, box.maxY),
				Mth.clamp(eyes.z, box.minZ, box.maxZ));
		return new EntityHitResult(best, point);
	}

	private void run(Minecraft mc, LocalPlayer player) {
		if (!this.maceDive.get()) {
			this.dive.reset();
		} else if (this.dive.tick(mc, player, new MaceDive.Options(this.prepRange.get(), this.shieldMode.get(), this.safeMode.get(),
				this.smashDelay.get().intValue(), this.mistakeChance.get()))) {
			resetBreak();
			return;
		}
		if (this.state != BreakState.IDLE && Hotbar.selected(player) != this.axeSlot) {
			resetBreak();
		}
		if (this.state == BreakState.SWAPPING_BACK) {
			if (--this.timer <= 0) {
				restoreSlot(player);
				resetBreak();
			}
			return;
		}

		if (this.mode.get() == Mode.WEAPON && !isWeapon(player.getMainHandItem())) {
			return;
		}
		LivingEntity target = mc.hitResult instanceof EntityHitResult hit && isTarget(player, hit.getEntity())
				? (LivingEntity) hit.getEntity() : null;
		boolean shielded = target != null && isShieldFacing(target, player);

		if (this.state == BreakState.SWITCHED_TO_AXE) {
			if (!shielded) {
				startSwapBack(player);
			} else if (--this.timer <= 0) {
				breakShield(mc, player);
			}
			return;
		}

		if (target == null) {
			return;
		}
		if (shielded && this.shieldMode.get() != ShieldMode.NONE) {
			if (this.shieldMode.get() == ShieldMode.IGNORE || !beginBreak(player)) {
				return;
			}
			if (this.state == BreakState.SWITCHED_TO_AXE) {
				if (this.timer <= 0) {
					breakShield(mc, player);
				}
				return;
			}
		}
		if (cooldownAllows(player)) {
			if (canCrit(player)) {
				dropSprint(player);
			}
			if (!ModuleManager.get(AttributeSwap.class).onAutoAttackHit(mc)) {
				attack(mc);
			}
			this.strWait = -1;
		}
	}

	private boolean cooldownAllows(LocalPlayer player) {
		if (player.getMainHandItem().is(Items.MACE) && MaceItem.canSmashAttack(player)) {
			return true;
		}
		if (this.delay.get() == Delay.NO_DELAY) {
			if (this.critsOnly.get() && !canCrit(player)) {
				return false;
			}
			return !this.str.get() || clickDue();
		}
		if (player.getAttackStrengthScale(0.5F) <= CRIT_CHARGE) {
			this.strWait = -1;
			return false;
		}
		if (canCrit(player)) {
			this.strWait = -1;
			return true;
		}
		if (this.critsOnly.get() || awaitsCrit(player)) {
			return false;
		}
		if (critChain() && ModuleManager.get(AutoJump.class).jumpsNext()) {
			return false;
		}
		if (!this.str.get()) {
			return true;
		}
		if (this.strWait < 0) {
			int min = (int) Math.min(this.strMin.get(), this.strMax.get());
			int max = (int) Math.max(this.strMin.get(), this.strMax.get());
			this.strWait = min + this.random.nextInt(max - min + 1);
			this.rechargedTick = player.tickCount;
		}
		return player.tickCount - this.rechargedTick >= this.strWait;
	}

	private static boolean critChain() {
		return ModuleManager.get(AutoJump.class).wantsCrits();
	}

	private boolean clickDue() {
		long now = System.nanoTime();
		if (now < this.nextClickNanos) {
			return false;
		}
		double low = Math.min(this.minCps.get(), this.maxCps.get());
		double high = Math.max(this.minCps.get(), this.maxCps.get());
		long gap = (long) (1.0E9 / (low + this.random.nextDouble() * (high - low)));
		long base = now - this.nextClickNanos > gap ? now : this.nextClickNanos;
		this.nextClickNanos = base + gap;
		return true;
	}

	private static boolean awaitsCrit(LocalPlayer player) {
		return !player.onGround()
				&& player.fallDistance <= 0.0
				&& player.getDeltaMovement().y > 0.0
				&& !player.isFallFlying()
				&& !player.onClimbable()
				&& !player.isInWater()
				&& !player.isMobilityRestricted()
				&& !player.isPassenger()
				&& !player.hasEffect(MobEffects.LEVITATION);
	}

	public static boolean canCrit(LocalPlayer player) {
		return player.getAttackStrengthScale(0.5F) > CRIT_CHARGE
				&& player.fallDistance > 0.0
				&& !player.onGround()
				&& !player.onClimbable()
				&& !player.isInWater()
				&& !player.isMobilityRestricted()
				&& !player.isPassenger();
	}

	private static void dropSprint(LocalPlayer player) {
		if (player.isSprinting()) {
			player.setSprinting(false);
			Access.sendIsSprintingIfNeeded(player);
		}
	}

	private boolean beginBreak(LocalPlayer player) {
		int slot = Hotbar.find(player, stack -> stack.is(ItemTags.AXES));
		if (slot == Hotbar.NOT_FOUND) {
			return false;
		}
		if (slot != Hotbar.selected(player)) {
			this.returnSlot = Hotbar.selected(player);
			this.axeSlot = slot;
			Hotbar.select(player, slot);
			this.state = BreakState.SWITCHED_TO_AXE;
			this.timer = this.breakDelay.get().intValue();
		}
		return true;
	}

	private void breakShield(Minecraft mc, LocalPlayer player) {
		attack(mc);
		startSwapBack(player);
	}

	private void startSwapBack(LocalPlayer player) {
		int delay = this.swapBackDelay.get().intValue();
		if (delay <= 0) {
			restoreSlot(player);
			resetBreak();
			return;
		}
		this.state = BreakState.SWAPPING_BACK;
		this.timer = delay;
	}

	private void restoreSlot(LocalPlayer player) {
		if (Hotbar.selected(player) == this.axeSlot) {
			Hotbar.select(player, this.returnSlot);
		}
	}

	private void resetBreak() {
		this.state = BreakState.IDLE;
		this.timer = 0;
		this.axeSlot = Hotbar.NOT_FOUND;
		this.returnSlot = Hotbar.NOT_FOUND;
	}

	static void attack(Minecraft mc) {
		Access.startAttack(mc);
	}

	private static boolean isWeapon(ItemStack stack) {
		return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(Items.MACE) || stack.is(Items.TRIDENT);
	}

	static boolean isTarget(LocalPlayer player, Entity entity) {
		if (!entity.isAlive() || player.isPassengerOfSameVehicle(entity) || NotMyFriendlies.isFriend(entity)) {
			return false;
		}
		if (entity instanceof Player target) {
			return !target.isSpectator() && !target.isInvisible();
		}
		return entity instanceof Enemy;
	}

	static boolean isShieldFacing(LivingEntity target, LocalPlayer player) {
		if (!target.isBlocking()) {
			return false;
		}
		Vec3 toAttacker = player.position().subtract(target.position());
		double horizontal = Math.sqrt(toAttacker.x * toAttacker.x + toAttacker.z * toAttacker.z);
		if (horizontal < SHIELD_OVERHEAD_RADIUS) {
			return true;
		}
		float yaw = target.getYHeadRot() * Mth.DEG_TO_RAD;
		return -Mth.sin(yaw) * toAttacker.x / horizontal + Mth.cos(yaw) * toAttacker.z / horizontal >= 0.0;
	}

	private enum BreakState {
		IDLE,
		SWITCHED_TO_AXE,
		SWAPPING_BACK
	}

	public enum Mode {
		WEAPON("Weapon"),
		ANY("Any");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum Delay {
		ITEM_DELAY("Item Delay"),
		NO_DELAY("No Delay");

		private final String label;

		Delay(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum ShieldMode {
		IGNORE("Wait"),
		BREAK("Break"),
		NONE("None");

		private final String label;

		ShieldMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
