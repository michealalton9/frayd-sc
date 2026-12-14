package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.hook.Access;
import com.dev.client.hook.FogHooks;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

public class Fog extends Module {
	private static final String CONFIG = "GroundFogConfig";
	private static final int CONFIG_SIZE = 80;
	private static final float MAX_THICKNESS = 0.98F;
	private static final int GROUND_SAMPLES = 2;
	private static final int GROUND_SPACING = 12;
	private static final float GROUND_RATE = 0.6F;
	private static final float INDOOR_RATE = 1.5F;
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
			.withLocation(Frayd.id("pipeline/ground_fog"))
			.withVertexShader("core/screenquad")
			.withFragmentShader(Frayd.id("post/ground_fog"))
			.withSampler("InSampler")
			.withSampler("DepthSampler")
			.withUniform(CONFIG, UniformType.UNIFORM_BUFFER)
			.build();

	private final NumberSetting thickness = register(new NumberSetting("Thickness", 40, 0, 100, 1, "%"));
	private final NumberSetting fogHeight = register(new NumberSetting("Fog Height", 16, 2, 64, 1, " blocks"));
	private final EnumSetting<GroundLevel> groundLevel = register(new EnumSetting<>("Ground Level", GroundLevel.AUTO));
	private final NumberSetting clearRadius = register(new NumberSetting("Clear Radius", 4, 0, 32, 1, " blocks"));
	private final BooleanSetting skyHaze = register(new BooleanSetting("Sky Haze", true));
	private final EnumSetting<ColorSource> colorSource = register(new EnumSetting<>("Color Source", ColorSource.VANILLA));
	private final ColorSetting color = register(new ColorSetting("Fog Color", 0xFFB8C8E0).opaque());
	private final NumberSetting saturation = register(new NumberSetting("Saturation", 0, -100, 100, 1, ""));
	private final NumberSetting contrast = register(new NumberSetting("Contrast", 0, -100, 100, 1, ""));
	private final NumberSetting brightness = register(new NumberSetting("Brightness", 0, -100, 100, 1, ""));

	private static TextureTarget scene;
	private static GpuBuffer config;
	private static final float[] vanillaColor = {0.75F, 0.85F, 1.0F};
	private static ClientLevel groundLevelOf;
	private static float ground;
	private static float outdoors = -1.0F;
	private static long lastNanos;

	public Fog() {
		super("Fog", Category.WORLD,
				"A low haze that hugs the ground: you still see as far as before, but distant terrain gets thicker with fog, and valleys more than hills. "
						+ "Not moved by StreamBypass.");
		this.color.visibleWhen(() -> this.colorSource.get() == ColorSource.CUSTOM);
	}

	public static void register() {
		RenderPipelines.register(PIPELINE);
	}

	@Override
	protected void onDisable() {
		groundLevelOf = null;
		outdoors = -1.0F;
		lastNanos = 0L;
	}

	boolean fitsSky() {
		return isEnabled() && this.colorSource.get() == ColorSource.FIT_TO_SKS && ModuleManager.get(ScriptSkyShade.class).isShading();
	}

	public static void noteVanillaColor(Vector4f fog) {
		vanillaColor[0] = fog.x;
		vanillaColor[1] = fog.y;
		vanillaColor[2] = fog.z;
	}

	public static void endMain(Minecraft mc) {
		Fog module = ModuleManager.get(Fog.class);
		ClientLevel level = mc.level;
		if (!module.isEnabled() || level == null || mc.player == null || AmbientLighting.irisShaders() || level.dimensionType().hasCeiling()) {
			return;
		}
		Camera camera = mc.gameRenderer.getMainCamera();
		FogType fluid = camera.getFluidInCamera();
		if (fluid != FogType.NONE && fluid != FogType.ATMOSPHERIC || FogHooks.hasShownEffectFog(camera)) {
			return;
		}
		long now = System.nanoTime();
		float frame = lastNanos == 0L ? 0.0F : Math.max(0.0F, Math.min(0.25F, (now - lastNanos) / 1.0E9F));
		lastNanos = now;
		Vec3 eye = camera.position();
		module.updateGround(level, eye, frame);
		float strength = module.updateOutdoors(level, eye, frame);
		float thick = Math.min(MAX_THICKNESS, module.thickness.get().floatValue() / 100.0F);
		if (thick <= 0.0F || strength <= 0.001F) {
			return;
		}
		RenderTarget main = mc.getMainRenderTarget();
		prepare(main);
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float fov = Access.getFov(mc.gameRenderer, camera, partialTick, true);
		float tanY = (float) Math.tan(Math.toRadians(fov) / 2.0);
		float tanX = tanY * main.width / (float) Math.max(1, main.height);
		Vector3fc forward = camera.forwardVector();
		Vector3fc up = camera.upVector();
		Vector3fc left = camera.leftVector();
		float reach = mc.options.getEffectiveRenderDistance() * 16.0F;
		float height = module.fogHeight.get().floatValue();
		float density = (float) (-Math.log(1.0 - thick) / reach);
		float[] rgb = module.fogColor();
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(config.slice(), Std140Builder.onStack(stack, CONFIG_SIZE)
					.putVec4(GameRenderer.PROJECTION_Z_NEAR, mc.gameRenderer.getDepthFar(), tanX, tanY)
					.putVec4(forward.y(), -left.y() * tanX, up.y() * tanY, (float) eye.y - ground)
					.putVec4(density, 1.0F / height, module.clearRadius.get().floatValue(), reach)
					.putVec4(rgb[0], rgb[1], rgb[2], strength)
					.putVec4(module.skyHaze.get() ? 1.0F : 0.0F, height, 0.0F, 0.0F)
					.get());
		}
		encoder.copyTextureToTexture(main.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd ground fog", main.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(PIPELINE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform(CONFIG, config);
			pass.bindTexture("InSampler", scene.getColorTextureView(), sampler);
			pass.bindTexture("DepthSampler", main.getDepthTextureView(), sampler);
			pass.draw(0, 3);
		}
	}

	private void updateGround(ClientLevel level, Vec3 eye, float frame) {
		float target;
		if (this.groundLevel.get() == GroundLevel.SEA_LEVEL) {
			target = level.getSeaLevel();
		} else {
			int x = (int) Math.floor(eye.x);
			int z = (int) Math.floor(eye.z);
			float sum = 0.0F;
			int count = 0;
			for (int dx = -GROUND_SAMPLES; dx <= GROUND_SAMPLES; dx++) {
				for (int dz = -GROUND_SAMPLES; dz <= GROUND_SAMPLES; dz++) {
					int sx = x + dx * GROUND_SPACING;
					int sz = z + dz * GROUND_SPACING;
					if (!level.hasChunkAt(new BlockPos(sx, 0, sz))) {
						continue;
					}
					int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, sx, sz);
					if (y > level.getMinY()) {
						sum += y;
						count++;
					}
				}
			}
			target = count > 0 ? sum / count : level.getSeaLevel();
		}
		if (groundLevelOf != level || frame <= 0.0F) {
			groundLevelOf = level;
			ground = target;
		} else {
			ground += (target - ground) * (1.0F - (float) Math.exp(-GROUND_RATE * frame));
		}
	}

	private float updateOutdoors(ClientLevel level, Vec3 eye, float frame) {
		float target = 1.0F;
		if (level.dimensionType().hasSkyLight()) {
			target = level.getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15.0F;
		}
		if (outdoors < 0.0F || frame <= 0.0F) {
			outdoors = target;
		} else {
			outdoors += (target - outdoors) * (1.0F - (float) Math.exp(-INDOOR_RATE * frame));
		}
		return outdoors;
	}

	private float[] fogColor() {
		float r = vanillaColor[0];
		float g = vanillaColor[1];
		float b = vanillaColor[2];
		ColorSource source = this.colorSource.get();
		if (source == ColorSource.CUSTOM) {
			int c = this.color.get();
			r = ARGB.redFloat(c);
			g = ARGB.greenFloat(c);
			b = ARGB.blueFloat(c);
		} else if (source == ColorSource.FIT_TO_SKS && fitsSky()) {
			float[] sky = AmbientPass.skyAverage();
			if (sky != null) {
				r = sky[0];
				g = sky[1];
				b = sky[2];
			}
		}
		float luma = 0.2126F * r + 0.7152F * g + 0.0722F * b;
		float sat = 1.0F + Math.max(-1.0F, this.saturation.get().floatValue() / 100.0F);
		r = luma + (r - luma) * sat;
		g = luma + (g - luma) * sat;
		b = luma + (b - luma) * sat;
		float con = 1.0F + this.contrast.get().floatValue() / 100.0F * 0.5F;
		float bright = 1.0F + this.brightness.get().floatValue() / 100.0F * 0.5F;
		return new float[] {clamp(((r - 0.5F) * con + 0.5F) * bright), clamp(((g - 0.5F) * con + 0.5F) * bright),
				clamp(((b - 0.5F) * con + 0.5F) * bright)};
	}

	private static void prepare(RenderTarget main) {
		if (scene == null) {
			scene = new TextureTarget("Frayd ground fog scene", main.width, main.height, false);
			config = RenderSystem.getDevice().createBuffer(() -> "Frayd ground fog config", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
					CONFIG_SIZE);
		} else if (scene.width != main.width || scene.height != main.height) {
			scene.resize(main.width, main.height);
		}
	}

	private static float clamp(float value) {
		return Math.max(0.0F, Math.min(1.0F, value));
	}

	public enum GroundLevel {
		AUTO("Auto"),
		SEA_LEVEL("Sea Level");

		private final String label;

		GroundLevel(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum ColorSource {
		VANILLA("Vanilla"),
		CUSTOM("Custom"),
		FIT_TO_SKS("Fit To SKS");

		private final String label;

		ColorSource(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
