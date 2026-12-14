package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.overheat.ArmsPass;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.BaseFinder;
import com.dev.client.module.render.DonutFinder;
import com.dev.client.module.render.PlayerDiEsti;
import com.dev.client.module.render.SusChunks;
import com.dev.client.module.render.BlockEsp;
import com.dev.client.module.render.BlockSelection;
import com.dev.client.module.render.FunnyFlight;
import com.dev.client.module.render.HitChams;
import com.dev.client.module.render.KillEffects;
import com.dev.client.module.render.NoRender;
import com.dev.client.module.render.ScreenProjection;
import com.dev.client.module.render.TimeChanger;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

public final class LevelHooks {
	private LevelHooks() {
	}

	public static Long dayTime(Level level) {
		if (!(level instanceof ClientLevel)) {
			return null;
		}
		TimeChanger timeChanger = ModuleManager.get(TimeChanger.class);
		return timeChanger.isEnabled() ? timeChanger.dayTime(level.getLevelData().getDayTime()) : null;
	}

	public static boolean afterSetBlock(boolean changed, Level level, BlockPos pos) {
		if (changed && level instanceof ClientLevel clientLevel) {
			ModuleManager.get(BlockEsp.class).onBlockChanged(clientLevel, pos, clientLevel.getBlockState(pos));
			ModuleManager.get(BaseFinder.class).onBlockChanged(clientLevel, pos, clientLevel.getBlockState(pos));
			ModuleManager.get(DonutFinder.class).onBlockChanged(clientLevel, pos, clientLevel.getBlockState(pos));
			ModuleManager.get(SusChunks.class).onBlockChanged(clientLevel, pos, clientLevel.getBlockState(pos));
			ModuleManager.get(PlayerDiEsti.class).onBlockChanged(clientLevel, pos, clientLevel.getBlockState(pos));
		}
		return changed;
	}

	public static Float weatherLevel(Level level) {
		return level instanceof ClientLevel && NoRender.hides(NoRender.Target.WEATHER) ? 0.0F : null;
	}

	public static boolean mobEffectBlocksSky(LivingEntity entity, Holder<MobEffect> effect) {
		return !NoRender.hidesEffect(effect) && entity.hasEffect(effect);
	}

	public static boolean hideBlockOutline() {
		return ModuleManager.get(BlockSelection.class).replacesOutline();
	}

	public static void beforeRenderLevel(GraphicsResourceAllocator allocator, DeltaTracker deltaTracker, boolean renderOutline, Camera camera,
			Matrix4f modelView, Matrix4f projection) {
		ScreenProjection.capture(modelView, projection, camera.position());
	}

	public static void beforeSubmitEntities(PoseStack poseStack, LevelRenderState levelState, SubmitNodeCollector collector) {
		Minecraft mc = Minecraft.getInstance();
		ArmsPass.takeFromWorld(mc, ModuleManager.get(Overheat.class), levelState);
		FunnyFlight.beforeEntities(mc, levelState);
		ModuleManager.get(HitChams.class).capture(mc, levelState);
		ModuleManager.get(KillEffects.class).beforeEntities(mc, poseStack, levelState, collector);
	}
}
