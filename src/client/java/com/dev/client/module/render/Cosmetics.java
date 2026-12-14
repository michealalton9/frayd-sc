package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.ChoiceSetting;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Cosmetics extends Module {
	private static final String NONE = "None";
	private static final float FLASH_MILLIS = 1000.0F;

	private final Map<CosmeticSlot, ChoiceSetting> slots = new EnumMap<>(CosmeticSlot.class);
	private final BooleanSetting modelHand;
	private final ButtonSetting openModels;
	private final ButtonSetting reloadModels;
	private final Set<Integer> dead = new HashSet<>();
	private long flashAt = Long.MIN_VALUE;

	public Cosmetics() {
		super("Cosmetics", Category.WORLD, "Wear client-side cosmetics, one per category. Only you can see them.");
		for (CosmeticSlot slot : CosmeticSlot.values()) {
			this.slots.put(slot, register(new ChoiceSetting(slot.label(), () -> options(slot), NONE)));
		}
		this.modelHand = register(new BooleanSetting("Player Model Hand", true));
		this.openModels = register(new ButtonSetting("Open Player Models Folder", FullPlayerModels::openFolder));
		this.reloadModels = register(new ButtonSetting("Reload Player Models", FullPlayerModels::reload));
	}

	@Override
	protected void onDisable() {
		FullPlayerModels.restore();
		FullPlayerModels.forget();
		this.dead.clear();
		this.flashAt = Long.MIN_VALUE;
	}

	public void tick(Minecraft mc) {
		if (!this.isEnabled() || mc.level == null || mc.player == null) {
			this.dead.clear();
			return;
		}
		Set<Integer> now = new HashSet<>();
		for (Player player : mc.level.players()) {
			if (player == mc.player || !player.isDeadOrDying()) {
				continue;
			}
			now.add(player.getId());
			if (!this.dead.contains(player.getId())) {
				this.flashAt = Util.getMillis();
			}
		}
		this.dead.clear();
		this.dead.addAll(now);
	}

	float flashStrength() {
		if (this.flashAt == Long.MIN_VALUE) {
			return 0.0F;
		}
		return 1.0F - Mth.clamp((Util.getMillis() - this.flashAt) / FLASH_MILLIS, 0.0F, 1.0F);
	}

	public boolean showsModelHand() {
		return this.isEnabled() && this.modelHand.get();
	}

	public String playerModel() {
		String value = this.slots.get(CosmeticSlot.PLAYER_MODEL).get();
		return value.isEmpty() || value.equals(NONE) || Cosmetic.byLabel(value) != null ? null : value;
	}

	public Cosmetic worn(CosmeticSlot slot) {
		Cosmetic cosmetic = Cosmetic.byLabel(this.slots.get(slot).get());
		return cosmetic != null && cosmetic.slot() == slot ? cosmetic : null;
	}

	private static List<String> options(CosmeticSlot slot) {
		List<String> options = new ArrayList<>();
		options.add(NONE);
		for (Cosmetic cosmetic : Cosmetic.values()) {
			if (cosmetic.slot() == slot) {
				options.add(cosmetic.label());
			}
		}
		if (slot == CosmeticSlot.PLAYER_MODEL) {
			options.addAll(FullPlayerModels.files());
		}
		return options;
	}
}
