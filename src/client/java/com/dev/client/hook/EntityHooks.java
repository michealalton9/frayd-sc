package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.other.NoFall;
import com.dev.client.module.render.EntityEsp;
import com.dev.client.module.render.Nametags;
import com.dev.client.module.render.PlayerEsp;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class EntityHooks {
	private EntityHooks() {
	}

	public static boolean suppressBounce(boolean original, Entity entity) {
		return original || entity == Minecraft.getInstance().player && ModuleManager.get(NoFall.class).cancelBounce();
	}

	public static boolean appearGlowing(Minecraft mc, Entity entity) {
		return glowColor(entity) != null || mc.shouldEntityAppearGlowing(entity);
	}

	public static int teamColor(Entity entity) {
		Integer color = glowColor(entity);
		return color != null ? color : entity.getTeamColor();
	}

	public static boolean hideNameTag(Entity entity) {
		return entity instanceof Player && ModuleManager.get(Nametags.class).hidesVanillaPlayerTags();
	}

	private static Integer glowColor(Entity entity) {
		Integer color = ModuleManager.get(PlayerEsp.class).glowColor(entity);
		return color != null ? color : ModuleManager.get(EntityEsp.class).glowColor(entity);
	}
}
