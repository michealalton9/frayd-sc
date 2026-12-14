package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.combat.Velocity;
import com.dev.client.module.movement.BoatFly;
import com.dev.client.module.movement.ElytraFly;
import com.dev.client.module.other.NoFall;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.EntityEsp;
import com.dev.client.module.render.Nametags;
import com.dev.client.module.render.PlayerEsp;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;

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

	public static void fluidPush(Entity entity, Vec3 motion) {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && entity == mc.player) {
			motion = ModuleManager.get(Velocity.class).fluidPush(mc.player, motion);
		}
		entity.setDeltaMovement(motion);
	}

	public static boolean push(Entity entity, double x, double y, double z) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || entity != mc.player) {
			return false;
		}
		double amount = ModuleManager.get(Velocity.class).entityPush();
		if (amount == 1.0) {
			return false;
		}
		if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)) {
			entity.setDeltaMovement(entity.getDeltaMovement().add(x * amount, y, z * amount));
		}
		return true;
	}

	public static boolean fishingPull(FishingHook hook, Entity target) {
		Minecraft mc = Minecraft.getInstance();
		return mc != null && target == mc.player && ModuleManager.get(Velocity.class).stopsFishing();
	}

	public static void boatMove(AbstractBoat boat, MoverType type, Vec3 movement) {
		Vec3 flown = ModuleManager.get(BoatFly.class).move(boat);
		boat.move(type, flown != null ? flown : movement);
	}

	public static Vec3 backOffFromEdge(Entity entity, Vec3 movement, MoverType type) {
		if (type == MoverType.SELF) {
			movement = ModuleManager.get(ElytraFly.class).limit(entity, movement, type);
			movement = ModuleManager.get(Overheat.class).scaleMovement(entity, movement);
		}
		return Access.maybeBackOffFromEdge(entity, movement, type);
	}
}
