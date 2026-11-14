package com.dev.client.module.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class MaceDive {
	private static final double START_CONE = 30.0;
	private static final int MIN_ATTACK_GAP = 4;
	private static final int GAP_JITTER = 2;
	private static final int MAX_WRONG_SLOT_TICKS = 6;

	private final Random random = new Random();

	private LivingEntity target;
	private int expectedSlot = Hotbar.NOT_FOUND;
	private boolean suppressed;
	private boolean spent;

	private boolean rolled;
	private Mistake mistake;
	private int lastAttackTick;
	private int attackGap;
	private int lastSwitchTick;
	private int switchSettle;
	private int pendingSlot;
	private int switchAt;
	private int smashDelay;
	private int wrongSlot;
	private int wrongSince;
	private int correctAt;

	MaceDive() {
		reset();
	}

	boolean tick(Minecraft mc, LocalPlayer player, Options options) {
		if (player.onGround()) {
			this.suppressed = false;
			this.spent = false;
			reset();
			return false;
		}
		if (this.spent) {
			return true;
		}
		int mace = Hotbar.find(player, stack -> stack.is(Items.MACE));
		if (this.suppressed || mace == Hotbar.NOT_FOUND) {
			reset();
			return false;
		}
		if (this.target != null && this.expectedSlot != Hotbar.NOT_FOUND && Hotbar.selected(player) != this.expectedSlot) {
			this.suppressed = true;
			reset();
			return false;
		}
		if (this.target != null && !stillTargetable(player, options.prepRange())) {
			if (this.expectedSlot != Hotbar.NOT_FOUND) {
				select(player, mace);
			}
			reset();
			return false;
		}
		if (this.target == null) {
			if (!player.isFallFlying()) {
				return false;
			}
			this.target = findTarget(mc, player, options.prepRange());
			if (this.target == null) {
				return false;
			}
		}

		if (player.isFallFlying()) {
			return true;
		}

		AutoAttack.ShieldMode shieldMode = options.safeMode() ? AutoAttack.ShieldMode.IGNORE : options.shieldMode();
		int axe = shieldMode == AutoAttack.ShieldMode.BREAK ? Hotbar.find(player, stack -> stack.is(ItemTags.AXES)) : Hotbar.NOT_FOUND;
		boolean shieldUp = shieldMode != AutoAttack.ShieldMode.NONE && AutoAttack.isShieldFacing(this.target, player);
		if (options.safeMode()) {
			safeStrike(mc, player, options, mace, shieldUp);
		} else {
			fastStrike(mc, player, mace, axe, shieldUp);
		}
		return true;
	}

	private void fastStrike(Minecraft mc, LocalPlayer player, int mace, int axe, boolean shielded) {
		select(player, shielded && axe != Hotbar.NOT_FOUND ? axe : mace);

		if (!onTarget(mc) || !MaceItem.canSmashAttack(player)) {
			return;
		}
		if (shielded) {
			if (axe == Hotbar.NOT_FOUND) {
				return;
			}
			AutoAttack.attack(mc);
			select(player, mace);
		}
		AutoAttack.attack(mc);
		reset();
	}

	private void safeStrike(Minecraft mc, LocalPlayer player, Options options, int mace, boolean shielded) {
		int now = player.tickCount;
		this.smashDelay = options.smashDelay();
		if (!this.rolled) {
			this.rolled = true;
			if (this.random.nextDouble() * 100.0 < options.mistakeChance()) {
				Mistake[] all = Mistake.values();
				this.mistake = all[this.random.nextInt(all.length)];
			}
		}
		boolean switched = false;

		if (this.wrongSlot != Hotbar.NOT_FOUND) {
			boolean lateCorrection = now - this.wrongSince > MAX_WRONG_SLOT_TICKS;
			if ((this.correctAt >= 0 && now >= this.correctAt) || lateCorrection) {
				switchTo(player, mace, now);
				this.wrongSlot = Hotbar.NOT_FOUND;
				this.correctAt = -1;
				switched = true;
			}
		} else if (Hotbar.selected(player) == mace) {
			this.pendingSlot = Hotbar.NOT_FOUND;
		} else {
			if (this.pendingSlot != mace) {
				this.pendingSlot = mace;
				this.switchAt = now + between(2, 3);
			}
			if (now >= this.switchAt && now - this.lastAttackTick >= this.attackGap) {
				switchTo(player, mace, now);
				switched = true;
			}
		}

		if (switched || shielded || !onTarget(mc) || now - this.lastSwitchTick < this.switchSettle || now - this.lastAttackTick < this.attackGap) {
			return;
		}
		int held = Hotbar.selected(player);
		if (this.wrongSlot != Hotbar.NOT_FOUND) {
			if (held == this.wrongSlot && this.correctAt < 0) {
				attack(mc, now);
				this.correctAt = now + between(1, 3);
			}
		} else if (held == mace && MaceItem.canSmashAttack(player)) {
			if (pending(Mistake.WRONG_SLOT)) {
				int wrong = adjacentSlot(mace);
				if (wrong != Hotbar.NOT_FOUND) {
					this.mistake = null;
					switchTo(player, wrong, now);
					this.wrongSlot = wrong;
					this.wrongSince = now;
					return;
				}
			}
			if (pending(Mistake.MISS_WINDOW)) {
				this.mistake = null;
				this.spent = true;
				reset();
				return;
			}
			attack(mc, now);
			reset();
		}
	}

	private int adjacentSlot(int slot) {
		List<Integer> options = new ArrayList<>(2);
		if (slot > 0) {
			options.add(slot - 1);
		}
		if (slot < Inventory.SELECTION_SIZE - 1) {
			options.add(slot + 1);
		}
		return options.isEmpty() ? Hotbar.NOT_FOUND : options.get(this.random.nextInt(options.size()));
	}

	private void switchTo(LocalPlayer player, int slot, int now) {
		select(player, slot);
		this.lastSwitchTick = now;
		this.switchSettle = between(1, 2);
		this.pendingSlot = Hotbar.NOT_FOUND;
	}

	private void attack(Minecraft mc, int now) {
		AutoAttack.attack(mc);
		this.lastAttackTick = now;
		this.attackGap = Math.max(MIN_ATTACK_GAP, this.smashDelay + between(-GAP_JITTER, GAP_JITTER));
	}

	private boolean pending(Mistake type) {
		return this.mistake == type;
	}

	private int between(int min, int max) {
		return min + this.random.nextInt(max - min + 1);
	}

	private boolean onTarget(Minecraft mc) {
		return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == this.target;
	}

	void reset() {
		this.target = null;
		this.expectedSlot = Hotbar.NOT_FOUND;
		this.rolled = false;
		this.mistake = null;
		this.lastAttackTick = Integer.MIN_VALUE / 2;
		this.attackGap = 0;
		this.lastSwitchTick = Integer.MIN_VALUE / 2;
		this.switchSettle = 0;
		this.pendingSlot = Hotbar.NOT_FOUND;
		this.switchAt = 0;
		this.wrongSlot = Hotbar.NOT_FOUND;
		this.wrongSince = 0;
		this.correctAt = -1;
	}

	private void select(LocalPlayer player, int slot) {
		Hotbar.select(player, slot);
		this.expectedSlot = slot;
	}

	private boolean stillTargetable(LocalPlayer player, double prepRange) {
		return this.target.level() == player.level()
				&& AutoAttack.isTarget(player, this.target)
				&& player.distanceTo(this.target) <= prepRange;
	}

	private static LivingEntity findTarget(Minecraft mc, LocalPlayer player, double prepRange) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1.0F);
		AABB area = player.getBoundingBox().inflate(prepRange);
		LivingEntity best = null;
		double bestAngle = START_CONE;

		for (LivingEntity entity : mc.level.getEntitiesOfClass(LivingEntity.class, area, e -> AutoAttack.isTarget(player, e))) {
			if (player.distanceTo(entity) > prepRange) {
				continue;
			}
			Vec3 toTarget = entity.getBoundingBox().getCenter().subtract(eye).normalize();
			double angle = Math.toDegrees(Math.acos(Mth.clamp(look.dot(toTarget), -1.0, 1.0)));
			if (angle >= bestAngle || !player.hasLineOfSight(entity)) {
				continue;
			}
			best = entity;
			bestAngle = angle;
		}
		return best;
	}

	record Options(double prepRange, AutoAttack.ShieldMode shieldMode, boolean safeMode, int smashDelay, double mistakeChance) {
	}

	private enum Mistake {
		WRONG_SLOT,
		MISS_WINDOW
	}
}
