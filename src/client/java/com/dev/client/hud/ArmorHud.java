package com.dev.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class ArmorHud {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int SLOT_SIZE = 16;

	private ArmorHud() {
	}

	public static void render(GuiGraphics graphics, Minecraft mc) {
		if (!HudSettings.ARMOR_HUD.get() || mc.gameMode == null || !mc.gameMode.canHurtPlayer()
				|| !(mc.getCameraEntity() instanceof Player player)) {
			return;
		}
		int x = graphics.guiWidth() / 2 + 28;
		int y = top(player, graphics.guiHeight());
		for (EquipmentSlot slot : SLOTS) {
			ItemStack stack = player.getItemBySlot(slot);
			graphics.renderItem(stack, x, y);
			graphics.renderItemDecorations(mc.font, stack, x, y);
			x += SLOT_SIZE;
		}
	}

	private static int top(Player player, int screenHeight) {
		int y = screenHeight - 39 - 10;
		int vehicleHearts = vehicleHearts(player);
		if (vehicleHearts == 0) {
			y -= 10;
		}
		y -= ((int) Math.ceil(vehicleHearts / 10.0) - 1) * 10;
		int maxAir = player.getMaxAirSupply();
		if (player.isEyeInFluid(FluidTags.WATER) || Math.min(player.getAirSupply(), maxAir) < maxAir) {
			y -= 10;
		}
		return y - 6;
	}

	private static int vehicleHearts(Player player) {
		if (!(player.getVehicle() instanceof LivingEntity vehicle) || !vehicle.showVehicleHealth()) {
			return 0;
		}
		return Math.min(30, (int) (vehicle.getMaxHealth() + 0.5F) / 2);
	}
}
