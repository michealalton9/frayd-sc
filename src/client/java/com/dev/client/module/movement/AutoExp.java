package com.dev.client.module.movement;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Items;

import java.util.Random;

public class AutoExp extends Module {
	private static final long MIN_GAP_NANOS = 50_000_000L;
	private static final long MAX_GAP_NANOS = 100_000_000L;

	private final BooleanSetting throwStr = register(new BooleanSetting("Throw STR", true));

	private final Random random = new Random();
	private int slot = -1;
	private long nextThrowNanos;

	public AutoExp() {
		super("AutoExp", Category.PLAYER,
				"Throw one experience bottle and it keeps throwing the rest for you until you run out or switch slots.");
	}

	@Override
	protected void onDisable() {
		this.slot = -1;
	}

	public boolean blocksVanillaUse(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || !holdsBottles(player)) {
			return false;
		}
		if (this.slot == player.getInventory().getSelectedSlot()) {
			return true;
		}
		this.slot = player.getInventory().getSelectedSlot();
		this.nextThrowNanos = System.nanoTime() + gap();
		return false;
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null) {
			this.slot = -1;
			return;
		}
		if (this.slot < 0) {
			return;
		}
		if (player.getInventory().getSelectedSlot() != this.slot) {
			this.slot = -1;
			return;
		}
		if (mc.screen != null || !holdsBottles(player) || player.isUsingItem()) {
			return;
		}
		long now = System.nanoTime();
		if (now < this.nextThrowNanos) {
			return;
		}
		long gap = gap();
		long base = now - this.nextThrowNanos > gap ? now : this.nextThrowNanos;
		this.nextThrowNanos = base + gap;
		Access.startUseItem(mc);
	}

	private long gap() {
		if (!this.throwStr.get()) {
			return MIN_GAP_NANOS;
		}
		return MIN_GAP_NANOS + (long) (this.random.nextDouble() * (MAX_GAP_NANOS - MIN_GAP_NANOS));
	}

	private static boolean holdsBottles(LocalPlayer player) {
		return player.getMainHandItem().is(Items.EXPERIENCE_BOTTLE);
	}
}
