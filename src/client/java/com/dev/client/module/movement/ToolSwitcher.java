package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.combat.Hotbar;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public class ToolSwitcher extends Module {
	private static final float CORRECT_DIVISOR = 30.0F;
	private static final float WRONG_DIVISOR = 100.0F;
	private static final float BETTER = 1.0001F;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.SWAP_BACK));
	private final NumberSetting swapBackDelay = register(new NumberSetting("Swap Back Delay", 5, 0, 20, 1, " ticks"));
	private final NumberSetting minDurability = register(new NumberSetting("Min Durability", 5, 0, 100, 1, ""));

	private int originalSlot = Hotbar.NOT_FOUND;
	private int toolSlot = Hotbar.NOT_FOUND;
	private int idleTicks;

	public ToolSwitcher() {
		super("ToolSwitcher", Category.PLAYER,
				"Switches to the fastest tool in your hotbar while you mine, then back to what you held when you stop (or keeps it, in Stay).");
		this.swapBackDelay.visibleWhen(() -> this.mode.get() == Mode.SWAP_BACK);
		this.minDurability.displayAs(value -> value <= 0 ? "Off" : Math.round(value) + " left");
	}

	@Override
	protected void onDisable() {
		forget();
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null) {
			forget();
			return;
		}
		int selected = Hotbar.selected(player);
		if (this.toolSlot != Hotbar.NOT_FOUND && selected != this.toolSlot) {
			forget();
		}
		BlockState state = target(mc, player);
		if (state != null) {
			this.idleTicks = 0;
			int best = best(mc, player, state);
			if (best != Hotbar.NOT_FOUND && best != selected) {
				if (this.originalSlot == Hotbar.NOT_FOUND) {
					this.originalSlot = selected;
				}
				Hotbar.select(player, best);
				this.toolSlot = best;
			}
			return;
		}
		if (this.originalSlot == Hotbar.NOT_FOUND) {
			return;
		}
		if (this.mode.get() == Mode.STAY) {
			forget();
			return;
		}
		if (++this.idleTicks <= this.swapBackDelay.get()) {
			return;
		}
		Hotbar.select(player, this.originalSlot);
		forget();
	}

	private static BlockState target(Minecraft mc, LocalPlayer player) {
		if (mc.screen != null || !mc.options.keyAttack.isDown() || player.isSpectator() || player.getAbilities().instabuild
				|| player.isUsingItem()) {
			return null;
		}
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		BlockState state = mc.level.getBlockState(hit.getBlockPos());
		return state.isAir() ? null : state;
	}

	private int best(Minecraft mc, LocalPlayer player, BlockState state) {
		Holder<Enchantment> efficiency = mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
				.get(Enchantments.EFFICIENCY).orElse(null);
		Inventory inventory = player.getInventory();
		int best = Hotbar.NOT_FOUND;
		float bestScore = score(inventory.getSelectedItem(), state, efficiency) * BETTER;
		for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (slot == inventory.getSelectedSlot() || worn(stack)) {
				continue;
			}
			float score = score(stack, state, efficiency);
			if (score > bestScore) {
				bestScore = score;
				best = slot;
			}
		}
		return best;
	}

	private static float score(ItemStack stack, BlockState state, Holder<Enchantment> efficiency) {
		float speed = stack.getDestroySpeed(state);
		if (speed > 1.0F && efficiency != null) {
			int level = EnchantmentHelper.getItemEnchantmentLevel(efficiency, stack);
			if (level > 0) {
				speed += level * level + 1;
			}
		}
		boolean wrong = state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state);
		return speed / (wrong ? WRONG_DIVISOR : CORRECT_DIVISOR);
	}

	private boolean worn(ItemStack stack) {
		int minimum = (int) Math.round(this.minDurability.get());
		return minimum > 0 && stack.isDamageableItem() && stack.getMaxDamage() - stack.getDamageValue() <= minimum;
	}

	private void forget() {
		this.originalSlot = Hotbar.NOT_FOUND;
		this.toolSlot = Hotbar.NOT_FOUND;
		this.idleTicks = 0;
	}

	public enum Mode {
		SWAP_BACK("Swap Back"),
		STAY("Stay");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
