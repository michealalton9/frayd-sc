package com.dev.client.hook;

import com.dev.client.module.render.AmbientLighting;
import com.dev.client.module.render.Fog;
import com.dev.client.module.render.NoRender;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;

import java.nio.ByteBuffer;

public final class FogHooks {
	private static final float NO_FOG_START = 1.0E7F;
	private static final float NO_FOG_END = 2.0E7F;

	private FogHooks() {
	}

	public static void updateBuffer(FogRenderer renderer, ByteBuffer buffer, int offset, Vector4f color, float environmentalStart,
			float environmentalEnd, float renderDistanceStart, float renderDistanceEnd, float skyEnd, float cloudEnd) {
		if (AmbientLighting.clearsVanillaFog()) {
			environmentalStart = NO_FOG_START;
			environmentalEnd = NO_FOG_END;
			renderDistanceStart = NO_FOG_START;
			renderDistanceEnd = NO_FOG_END;
		} else if (NoRender.hides(NoRender.Target.FOG)) {
			Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
			FogType fogType = Access.fogType(renderer, camera);
			boolean inAir = fogType == FogType.ATMOSPHERIC || fogType == FogType.NONE;
			boolean inWater = fogType == FogType.WATER;
			if ((inAir || inWater) && !hasShownEffectFog(camera)) {
				environmentalStart = NO_FOG_START;
				environmentalEnd = NO_FOG_END;
				renderDistanceStart = NO_FOG_START;
				renderDistanceEnd = NO_FOG_END;
				if (inWater) {
					skyEnd = NO_FOG_END;
					cloudEnd = NO_FOG_END;
				}
			}
		}
		Fog.noteVanillaColor(color);
		Access.updateFogBuffer(renderer, buffer, offset, color, environmentalStart, environmentalEnd, renderDistanceStart,
				renderDistanceEnd, skyEnd, cloudEnd);
	}

	public static void afterAtmosphericFog(FogData data, Camera camera) {
		if (AmbientLighting.clearsVanillaFog() || NoRender.hides(NoRender.Target.FOG) && !hasShownEffectFog(camera)) {
			data.environmentalStart = NO_FOG_START;
			data.environmentalEnd = NO_FOG_END;
		}
	}

	public static void afterWaterFog(FogData data, Camera camera) {
		if (NoRender.hides(NoRender.Target.FOG) && !hasShownEffectFog(camera)) {
			data.environmentalStart = NO_FOG_START;
			data.environmentalEnd = NO_FOG_END;
			data.skyEnd = NO_FOG_END;
			data.cloudEnd = NO_FOG_END;
		}
	}

	public static boolean hasShownEffectFog(Camera camera) {
		if (!(camera.entity() instanceof LivingEntity entity)) {
			return false;
		}
		return (entity.hasEffect(MobEffects.BLINDNESS) && !NoRender.hides(NoRender.Target.BLINDNESS))
				|| (entity.hasEffect(MobEffects.DARKNESS) && !NoRender.hides(NoRender.Target.DARKNESS));
	}
}
