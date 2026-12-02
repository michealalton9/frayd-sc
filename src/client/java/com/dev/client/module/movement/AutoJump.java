package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.combat.AutoAttack;
import com.dev.client.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;

public class AutoJump extends Module {
	private static final int CHAIN_TICKS = 40;

	private final BooleanSetting swordAwareness = register(new BooleanSetting("Sword Awareness", false));
	private final BooleanSetting jumpReset = register(new BooleanSetting("JumpReset", true));

	private boolean armed;
	private boolean pressed;
	private boolean resetPending;
	private int lastCritTick = Integer.MIN_VALUE / 2;
	private int lastHurtTime;

	public AutoJump() {
		super("AutoJump", Category.MOVEMENT, "Keeps jumping for you. With Sword Awareness, it only jumps again after you land a crit, so you can crit again.");
		this.jumpReset.visibleWhen(this.swordAwareness::get);
	}

	@Override
	protected void onEnable() {
		clear();
	}

	@Override
	protected void onDisable() {
		clear();
	}

	private void clear() {
		this.armed = false;
		this.pressed = false;
		this.resetPending = false;
		this.lastHurtTime = 0;
	}

	public boolean wantsCrits() {
		return isEnabled() && this.swordAwareness.get();
	}

	public boolean jumpsNext() {
		return wantsCrits() && (this.armed || this.resetPending);
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || !canJump(player)) {
			clear();
			return;
		}
		if (this.pressed && !player.onGround()) {
			this.armed = false;
		}
		boolean hurt = player.hurtTime > 0 && this.lastHurtTime == 0;
		this.lastHurtTime = player.hurtTime;
		if (hurt && this.swordAwareness.get() && this.jumpReset.get() && player.tickCount - this.lastCritTick <= CHAIN_TICKS) {
			this.resetPending = true;
		}
	}

	public void onAttack(LocalPlayer player, Entity target) {
		if (isEnabled() && target instanceof LivingEntity && AutoAttack.canCrit(player) && !player.isSprinting()) {
			this.armed = true;
			this.resetPending = false;
			this.lastCritTick = player.tickCount;
		}
	}

	public Input input(Input keys) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		this.pressed = false;
		if (!isEnabled() || player == null || mc.screen != null || keys.jump() || !player.onGround() || !canJump(player)) {
			return keys;
		}
		if (this.swordAwareness.get() && !this.armed) {
			if (!this.resetPending) {
				return keys;
			}
			this.resetPending = false;
		}
		this.pressed = true;
		return new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), true, keys.shift(), keys.sprint());
	}

	private static boolean canJump(LocalPlayer player) {
		return !player.getAbilities().flying && !player.isFallFlying() && !player.isPassenger() && !player.onClimbable()
				&& !player.isInWater() && !player.isInLava();
	}
}
