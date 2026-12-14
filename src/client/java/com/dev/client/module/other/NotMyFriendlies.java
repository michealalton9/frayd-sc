package com.dev.client.module.other;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.NameListSetting;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public class NotMyFriendlies extends Module {
	private final NameListSetting players = register(new NameListSetting("Players"));

	public NotMyFriendlies() {
		super("NotMyFriendlies!", Category.CLIENT, "Players on this list are never targeted by combat modules like AimAssist and AutoAttack.");
	}

	public static boolean isFriend(Entity entity) {
		NotMyFriendlies module = ModuleManager.get(NotMyFriendlies.class);
		return module.isEnabled() && entity instanceof Player player && module.players.contains(player.getGameProfile().name());
	}

	public static boolean listed(String name) {
		return ModuleManager.get(NotMyFriendlies.class).players.contains(name);
	}
}
