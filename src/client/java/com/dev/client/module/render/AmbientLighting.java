package com.dev.client.module.render;

import com.dev.client.hook.FogHooks;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;

import java.lang.reflect.Method;

public class AmbientLighting extends Module {
	private final HeaderSetting fogHeader = register(new HeaderSetting("Fog"));
	private final BooleanSetting skyBlendFog = register(new BooleanSetting("Sky Blend Fog", true));
	private final NumberSetting fogStart = register(new NumberSetting("Fog Start", 70, 0, 100, 5, "%"));
	private final NumberSetting fogEnd = register(new NumberSetting("Fog End", 100, 10, 150, 5, "%"));
	private final HeaderSetting lookHeader = register(new HeaderSetting("Look"));
	private final EnumSetting<Style> style = register(new EnumSetting<>("Style", Style.NEUTRAL));
	private final ColorSetting tintColor = register(new ColorSetting("Tint Color", 0xFFFFC890).opaque());
	private final NumberSetting strength = register(new NumberSetting("Strength", 15, 0, 100, 1, "%"));
	private final NumberSetting warmth = register(new NumberSetting("Warmth", 0, -100, 100, 1, ""));
	private final NumberSetting saturation = register(new NumberSetting("Saturation", 0, -100, 100, 1, ""));
	private final NumberSetting contrast = register(new NumberSetting("Contrast", 0, -100, 100, 1, ""));
	private final NumberSetting brightness = register(new NumberSetting("Brightness", 0, -100, 100, 1, ""));
	private final NumberSetting vignette = register(new NumberSetting("Vignette", 0, 0, 100, 1, "%"));
	private final NumberSetting underwaterStrength = register(new NumberSetting("Underwater Strength", 0, 0, 100, 5, "%"));
	private final BooleanSetting fitToSks = register(new BooleanSetting("Fit To SKS", false));

	private static Method irisInUse;
	private static Object irisApi;
	private static boolean irisLooked;
	private float gradeScale = 1.0F;
	private long lastFrame;

	public AmbientLighting() {
		super("Ambient Lighting", Category.WORLD,
				"Subtly changes the game's overall colour, and blends distant terrain into the sky (your Script Sky Shader too) instead of a fog band. "
						+ "Not moved by StreamBypass.");
		this.fogStart.visibleWhen(this.skyBlendFog::get);
		this.fogEnd.visibleWhen(this.skyBlendFog::get);
		this.tintColor.visibleWhen(() -> this.style.get() == Style.CUSTOM && !this.fitToSks.get());
	}

	@Override
	protected void onDisable() {
		AmbientPass.forget();
		this.gradeScale = 1.0F;
		this.lastFrame = 0L;
	}

	public static AmbientLighting get() {
		return ModuleManager.get(AmbientLighting.class);
	}

	boolean blendsFog(Minecraft mc) {
		if (!isEnabled() || !this.skyBlendFog.get() || mc.level == null || irisShaders()) {
			return false;
		}
		if (mc.level.dimensionType().skybox() == DimensionType.Skybox.NONE) {
			return false;
		}
		return cameraInAir(mc);
	}

	static boolean cameraInAir(Minecraft mc) {
		Camera camera = mc.gameRenderer.getMainCamera();
		FogType fluid = camera.getFluidInCamera();
		return (fluid == FogType.NONE || fluid == FogType.ATMOSPHERIC) && !FogHooks.hasShownEffectFog(camera);
	}

	float updateGradeScale(Minecraft mc) {
		long now = System.nanoTime();
		float seconds = this.lastFrame == 0L ? 1.0F : Math.min(1.0F, (now - this.lastFrame) / 1.0E9F);
		this.lastFrame = now;
		float target = cameraInAir(mc) ? 1.0F : this.underwaterStrength.get().floatValue() / 100.0F;
		this.gradeScale += (target - this.gradeScale) * (1.0F - (float) Math.exp(-6.0F * seconds));
		if (Math.abs(target - this.gradeScale) < 0.002F) {
			this.gradeScale = target;
		}
		return this.gradeScale;
	}

	public static boolean clearsVanillaFog() {
		Minecraft mc = Minecraft.getInstance();
		return AmbientPass.captureWorks() && get().blendsFog(mc);
	}

	boolean fits() {
		return isEnabled() && this.fitToSks.get() && ModuleManager.get(ScriptSkyShade.class).isShading();
	}

	boolean grades() {
		return fits() || this.style.get() != Style.NEUTRAL || this.warmth.get() != 0.0 || this.saturation.get() != 0.0
				|| this.contrast.get() != 0.0 || this.brightness.get() != 0.0 || this.vignette.get() > 0.0;
	}

	float fogStartFraction() {
		return this.fogStart.get().floatValue() / 100.0F;
	}

	float fogEndFraction() {
		return this.fogEnd.get().floatValue() / 100.0F;
	}

	int tint() {
		return this.style.get() == Style.CUSTOM ? this.tintColor.get() : this.style.get().tint;
	}

	float tintStrength() {
		return this.style.get() == Style.NEUTRAL && !fits() ? 0.0F : this.strength.get().floatValue() / 100.0F;
	}

	float warmthAmount() {
		return (this.style.get().warmth + this.warmth.get().floatValue()) / 100.0F * 0.15F;
	}

	float saturationAmount() {
		return Math.max(-1.0F, (this.style.get().saturation + this.saturation.get().floatValue()) / 100.0F);
	}

	float contrastAmount() {
		return (this.style.get().contrast + this.contrast.get().floatValue()) / 100.0F * 0.5F;
	}

	float brightnessAmount() {
		return (this.style.get().brightness + this.brightness.get().floatValue()) / 100.0F * 0.5F;
	}

	float vignetteAmount() {
		return this.vignette.get().floatValue() / 100.0F;
	}

	static boolean irisShaders() {
		if (!irisLooked) {
			irisLooked = true;
			if (FabricLoader.getInstance().isModLoaded("iris")) {
				try {
					Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
					irisApi = type.getMethod("getInstance").invoke(null);
					irisInUse = type.getMethod("isShaderPackInUse");
				} catch (ReflectiveOperationException | LinkageError e) {
					irisInUse = null;
				}
			}
		}
		if (irisInUse == null) {
			return false;
		}
		try {
			return (boolean) irisInUse.invoke(irisApi);
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}

	public enum Style {
		NEUTRAL("Neutral", 0xFFFFFFFF, 0, 0, 0, 0),
		WARM("Warm", 0xFFFFB070, 40, 5, 0, 0),
		COOL("Cool", 0xFF80B0FF, -40, 0, 0, 0),
		DUSK("Dusk", 0xFFFF8FA0, 20, 10, 5, 0),
		MOODY("Moody", 0xFF7090A0, 0, -25, 20, -10),
		CUSTOM("Custom", 0xFFFFFFFF, 0, 0, 0, 0);

		private final String label;
		final int tint;
		final float warmth;
		final float saturation;
		final float contrast;
		final float brightness;

		Style(String label, int tint, float warmth, float saturation, float contrast, float brightness) {
			this.label = label;
			this.tint = tint;
			this.warmth = warmth;
			this.saturation = saturation;
			this.contrast = contrast;
			this.brightness = brightness;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
