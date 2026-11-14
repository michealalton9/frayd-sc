package com.dev.client.module.movement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Ledge {
	private Ledge() {
	}

	static boolean wouldFall(Minecraft mc, LocalPlayer player, Vec3 direction, double distance) {
		double dx = direction.x * distance;
		double dz = direction.z * distance;
		AABB box = player.getBoundingBox();
		double drop = player.maxUpStep();
		return mc.level.noCollision(player, new AABB(box.minX + 1.0E-7 + dx, box.minY - drop - 1.0E-7, box.minZ + 1.0E-7 + dz,
				box.maxX - 1.0E-7 + dx, box.minY, box.maxZ - 1.0E-7 + dz));
	}

	static Vec3 inputDirection(LocalPlayer player, double left, double forward) {
		if (left == 0.0 && forward == 0.0) {
			return Vec3.ZERO;
		}
		double yaw = Math.toRadians(player.getYRot());
		double sin = Math.sin(yaw);
		double cos = Math.cos(yaw);
		return new Vec3(left * cos - forward * sin, 0.0, forward * cos + left * sin).normalize();
	}
}
