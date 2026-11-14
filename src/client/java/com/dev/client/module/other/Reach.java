package com.dev.client.module.other;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;

public class Reach extends Module {
	private static final double MAX_EXTRA = 5.0;

	private final BooleanSetting attackRange = register(new BooleanSetting("Attack Range", true));
	private final NumberSetting extraAttackRange = register(new NumberSetting("Extra: Attack", 1, 0, MAX_EXTRA, 0.1, " blocks"));
	private final BooleanSetting blockReach = register(new BooleanSetting("Block Reach", false));
	private final NumberSetting extraBlockReach = register(new NumberSetting("Extra: Block", 1, 0, MAX_EXTRA, 0.1, " blocks"));

	public Reach() {
		super("Reach", Category.COMBAT, "Lets you hit and reach blocks from further away.");
		this.extraAttackRange.visibleWhen(this.attackRange::get);
		this.extraBlockReach.visibleWhen(this.blockReach::get);
		this.extraAttackRange.displayAs(Reach::formatExtra);
		this.extraBlockReach.displayAs(Reach::formatExtra);
	}

	public double entityRange(double vanilla) {
		return isEnabled() && this.attackRange.get() ? vanilla + this.extraAttackRange.get() : vanilla;
	}

	public double blockRange(double vanilla) {
		return isEnabled() && this.blockReach.get() ? vanilla + this.extraBlockReach.get() : vanilla;
	}

	private static String formatExtra(double blocks) {
		return String.format("+%.1f blocks", blocks);
	}
}
