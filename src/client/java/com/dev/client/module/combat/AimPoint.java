package com.dev.client.module.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public enum AimPoint {
	HEAD("Head"),
	BODY("Body"),
	LEGS("Legs"),
	CUSTOM("Custom");

	private final String label;

	AimPoint(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return this.label;
	}

	public Vec3 locate(LivingEntity entity) {
		AABB box = entity.getBoundingBox();
		return switch (this) {
			case HEAD -> entity.getEyePosition();
			case BODY, CUSTOM -> box.getCenter();
			case LEGS -> new Vec3((box.minX + box.maxX) / 2.0, box.minY + box.getYsize() * 0.2, (box.minZ + box.maxZ) / 2.0);
		};
	}
}
