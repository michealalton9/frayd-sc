package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.Jesus;
import com.dev.client.module.movement.Step;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class FluidHooks {
	private FluidHooks() {
	}

	public static VoxelShape liquidShape(VoxelShape original, BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || !(context instanceof EntityCollisionContext entityContext) || entityContext.getEntity() != mc.player) {
			return original;
		}
		return ModuleManager.get(Jesus.class).liquidShape(original, state.getFluidState(), level, pos, mc.player);
	}

	public static boolean fluidInside(FluidState fluid, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier) {
		Minecraft mc = Minecraft.getInstance();
		return mc != null && mc.player != null && entity == mc.player && ModuleManager.get(Jesus.class).standsOn(fluid, level, pos, mc.player);
	}

	public static float maxUpStep(float original, LivingEntity entity) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || entity != mc.player) {
			return original;
		}
		float step = ModuleManager.get(Jesus.class).maxUpStep(original, mc.player);
		return ModuleManager.get(Step.class).maxUpStep(step, mc.player);
	}

	public static Boolean walkOnPowderSnow(Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		return mc != null && mc.player != null && entity == mc.player && ModuleManager.get(Jesus.class).walksOnPowderSnow(mc.player) ? Boolean.TRUE : null;
	}
}
