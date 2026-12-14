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
	private final BooleanSetting swordAwareness = register(new BooleanSetting("Sword Awareness", false));

	private boolean armed;
	private boolean pressed;

	public AutoJump() {
		super("AutoJump", Category.MOVEMENT, "Keeps jumping for you. With Sword Awareness, it only jumps again after you land a crit, so you can crit again.");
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
	}

	public boolean wantsCrits() {
		return isEnabled() && this.swordAwareness.get();
	}

	public boolean jumpsNext() {
		return wantsCrits() && this.armed;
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
	}

	public void onAttack(LocalPlayer player, Entity target) {
		if (isEnabled() && target instanceof LivingEntity && AutoAttack.canCrit(player) && !player.isSprinting()) {
			this.armed = true;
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
			return keys;
		}
		this.pressed = true;
		return new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), true, keys.shift(), keys.sprint());
	}

	private static boolean canJump(LocalPlayer player) {
		return !player.getAbilities().flying && !player.isFallFlying() && !player.isPassenger() && !player.onClimbable()
				&& !player.isInWater() && !player.isInLava();
	}
}
