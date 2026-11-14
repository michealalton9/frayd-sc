package com.dev.client.module.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

public final class Hotbar {
	public static final int NOT_FOUND = -1;

	private Hotbar() {
	}

	public static int find(LocalPlayer player, Predicate<ItemStack> matches) {
		Inventory inventory = player.getInventory();
		if (matches.test(inventory.getSelectedItem())) {
			return inventory.getSelectedSlot();
		}
		for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
			if (matches.test(inventory.getItem(slot))) {
				return slot;
			}
		}
		return NOT_FOUND;
	}

	public static int selected(LocalPlayer player) {
		return player.getInventory().getSelectedSlot();
	}

	public static void select(LocalPlayer player, int slot) {
		if (slot != NOT_FOUND && selected(player) != slot) {
			player.getInventory().setSelectedSlot(slot);
		}
	}
}
