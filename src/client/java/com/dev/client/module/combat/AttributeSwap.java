package com.dev.client.module.combat;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class AttributeSwap extends Module {
	private final BooleanSetting spearLunge = register(new BooleanSetting("Spear Lunge", true));
	private final BooleanSetting noLimit = register(new BooleanSetting("NO LIMIT!!1", false));
	private final NumberSetting mlps = register(new NumberSetting("MLPS", 4, 1, 4, 1, ""));
	private final NumberSetting hunger = register(new NumberSetting("Hunger", 3, 0, 10, 0.5, ""));
	private final BooleanSetting swap = register(new BooleanSetting("Swap", false));
	private final EnumSetting<AppliesTo> appliesTo = register(new EnumSetting<>("Applies To", AppliesTo.MY_CLICKS));
	private final BooleanSetting fullyRecharged = register(new BooleanSetting("Fully Recharged", true));

	private int lastLungeTick = Integer.MIN_VALUE / 2;

	public AttributeSwap() {
		super("AttributeSwap", Category.COMBAT, "Swaps items for a single tick so one hit gets the best of two items.");
		this.noLimit.visibleWhen(this.spearLunge::get);
		this.mlps.visibleWhen(() -> this.spearLunge.get() && !this.noLimit.get());
		this.hunger.visibleWhen(this.spearLunge::get);
		this.hunger.displayAs(bars -> bars == 0 ? "Off" : formatBars(bars));
		this.appliesTo.visibleWhen(this.swap::get);
		this.fullyRecharged.visibleWhen(this.swap::get);
	}

	public boolean onAttackClick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null || mc.hitResult == null) {
			return false;
		}
		if (mc.hitResult.getType() == HitResult.Type.ENTITY) {
			return this.appliesTo.get() == AppliesTo.MY_CLICKS && trySwapHit(mc);
		}
		return mc.hitResult.getType() == HitResult.Type.MISS && this.spearLunge.get() && tryLunge(mc, player);
	}

	public boolean onAutoAttackHit(Minecraft mc) {
		return isEnabled() && mc.player != null && mc.gameMode != null
				&& this.appliesTo.get() == AppliesTo.AUTO_ATTACK && trySwapHit(mc);
	}

	private boolean tryLunge(Minecraft mc, LocalPlayer player) {
		if (isSpear(player.getMainHandItem())) {
			return false;
		}
		int spear = findLungeSpear(mc, player);
		if (spear == Hotbar.NOT_FOUND) {
			return false;
		}
		double guard = this.hunger.get();
		if (guard > 0 && player.getFoodData().getFoodLevel() <= guard * 2) {
			return false;
		}

		int sinceLast = player.tickCount - this.lastLungeTick;
		int minTicks = (int) Math.ceil(20.0 / this.mlps.get());
		if (!this.noLimit.get() && sinceLast >= 0 && sinceLast < minTicks) {
			return true;
		}
		if (player.cannotAttackWithItem(player.getInventory().getItem(spear), 0)) {
			return true;
		}
		hitWith(mc, player, spear);
		this.lastLungeTick = player.tickCount;
		return true;
	}

	private boolean trySwapHit(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!this.swap.get() || !(mc.hitResult instanceof EntityHitResult hit)) {
			return false;
		}
		ItemStack held = player.getMainHandItem();
		if (held.is(Items.MACE) || isSpear(held)) {
			return false;
		}
		if (hit.getEntity() instanceof LivingEntity target && AutoAttack.isShieldFacing(target, player)) {
			return false;
		}
		if (this.fullyRecharged.get() && player.getAttackStrengthScale(0.5F) < 1.0F) {
			return false;
		}
		int mace = Hotbar.find(player, stack -> stack.is(Items.MACE));
		if (mace == Hotbar.NOT_FOUND) {
			return false;
		}
		hitWith(mc, player, mace);
		return true;
	}

	private static void hitWith(Minecraft mc, LocalPlayer player, int slot) {
		int held = Hotbar.selected(player);
		Hotbar.select(player, slot);
		Access.startAttack(mc);
		Hotbar.select(player, held);
		Access.ensureHasSentCarriedItem(mc.gameMode);
	}

	private static int findLungeSpear(Minecraft mc, LocalPlayer player) {
		Holder<Enchantment> lunge = mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LUNGE);
		int best = Hotbar.NOT_FOUND;
		int bestLevel = 0;
		for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (!isSpear(stack)) {
				continue;
			}
			int level = EnchantmentHelper.getItemEnchantmentLevel(lunge, stack);
			if (level > bestLevel) {
				best = slot;
				bestLevel = level;
			}
		}
		return best;
	}

	private static boolean isSpear(ItemStack stack) {
		return stack.has(DataComponents.PIERCING_WEAPON);
	}

	private static String formatBars(double bars) {
		String number = bars == Math.floor(bars) ? String.valueOf((int) bars) : String.valueOf(bars);
		return number + (bars == 1 ? " Bar" : " Bars");
	}

	public enum AppliesTo {
		MY_CLICKS("My Clicks"),
		AUTO_ATTACK("AutoAttack");

		private final String label;

		AppliesTo(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
