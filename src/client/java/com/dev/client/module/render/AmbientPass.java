package com.dev.client.module.render;

import com.dev.Frayd;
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
import com.dev.client.hook.Access;
import com.dev.client.module.ModuleManager;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.OptionalInt;

public final class AmbientPass {
	private static final String CONFIG = "AmbientConfig";
	private static final int CONFIG_SIZE = 80;
	private static final float AVERAGE_RATE = 0.08F;
	private static final RenderPipeline AMBIENT = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
			.withLocation(Frayd.id("pipeline/ambient_lighting"))
			.withVertexShader("core/screenquad")
			.withFragmentShader(Frayd.id("post/ambient_lighting"))
			.withSampler("InSampler")
			.withSampler("SkySampler")
			.withSampler("DepthSampler")
			.withSampler("AvgSampler")
			.withUniform(CONFIG, UniformType.UNIFORM_BUFFER)
			.build();
	private static final RenderPipeline AVERAGE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
			.withLocation(Frayd.id("pipeline/ambient_average"))
			.withVertexShader("core/screenquad")
			.withFragmentShader(Frayd.id("post/ambient_average"))
			.withSampler("InSampler")
			.withSampler("PrevSampler")
			.withUniform(CONFIG, UniformType.UNIFORM_BUFFER)
			.build();

	private static TextureTarget scene;
	private static TextureTarget sky;
	private static final TextureTarget[] averages = new TextureTarget[2];
	private static int averageIndex;
	private static boolean averageFresh = true;
	private static GpuBuffer config;
	private static GpuBuffer averageConfig;
	private static boolean skyCaptured;
	private static boolean captureWorks;
	private static final int READ_EVERY = 5;
	private static GpuBuffer readBuffer;
	private static boolean reading;
	private static int readIn;
	private static volatile float[] average;

	private AmbientPass() {
	}

	public static void register() {
		RenderPipelines.register(AMBIENT);
		RenderPipelines.register(AVERAGE);
	}

	static boolean captureWorks() {
		return captureWorks;
	}

	static void forget() {
		captureWorks = false;
		skyCaptured = false;
		averageFresh = true;
	}

	public static void startMain(Minecraft mc) {
		skyCaptured = false;
		if (mc.level == null || AmbientLighting.irisShaders()) {
			return;
		}
		AmbientLighting module = AmbientLighting.get();
		boolean fog = module.blendsFog(mc);
		boolean fit = module.fits() || ModuleManager.get(Fog.class).fitsSky();
		if (!fit) {
			average = null;
		}
		if (!fog && !(fit && AmbientLighting.cameraInAir(mc))) {
			return;
		}
		RenderTarget main = mc.getMainRenderTarget();
		prepare(main);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.copyTextureToTexture(main.getColorTexture(), sky.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
		skyCaptured = true;
		captureWorks = true;
		if (fit) {
			average(encoder);
			readBack(encoder);
		} else {
			averageFresh = true;
			average = null;
		}
	}

	public static float[] skyAverage() {
		return average;
	}

	private static void readBack(CommandEncoder encoder) {
		if (reading || --readIn > 0) {
			return;
		}
		readIn = READ_EVERY;
		if (readBuffer == null) {
			readBuffer = RenderSystem.getDevice().createBuffer(() -> "Frayd sky average readback", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
					4);
		}
		reading = true;
		GpuBuffer buffer = readBuffer;
		encoder.copyTextureToBuffer(averages[averageIndex].getColorTexture(), buffer, 0, () -> {
			try (GpuBuffer.MappedView view = encoder.mapBuffer(buffer, true, false)) {
				ByteBuffer data = view.data();
				average = new float[] {(data.get(0) & 255) / 255.0F, (data.get(1) & 255) / 255.0F, (data.get(2) & 255) / 255.0F};
			} finally {
				reading = false;
			}
		}, 0);
	}

	private static void average(CommandEncoder encoder) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(averageConfig.slice(), Std140Builder.onStack(stack, CONFIG_SIZE)
					.putVec4(0.0F, 0.0F, 0.0F, 0.0F)
					.putVec4(0.0F, 0.0F, 0.0F, 0.0F)
					.putVec4(0.0F, 0.0F, 0.0F, 0.0F)
					.putVec4(0.0F, 0.0F, 0.0F, 0.0F)
					.putVec4(0.0F, 0.0F, averageFresh ? 1.0F : AVERAGE_RATE, 0.0F)
					.get());
		}
		TextureTarget previous = averages[averageIndex];
		TextureTarget next = averages[1 - averageIndex];
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd ambient average", next.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(AVERAGE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform(CONFIG, averageConfig);
			pass.bindTexture("InSampler", sky.getColorTextureView(), sampler);
			pass.bindTexture("PrevSampler", previous.getColorTextureView(), sampler);
			pass.draw(0, 3);
		}
		averageIndex = 1 - averageIndex;
		averageFresh = false;
	}

	public static void endMain(Minecraft mc) {
		boolean captured = skyCaptured;
		skyCaptured = false;
		AmbientLighting module = AmbientLighting.get();
		if (!module.isEnabled() || mc.level == null || AmbientLighting.irisShaders()) {
			return;
		}
		boolean fog = captured && module.blendsFog(mc);
		boolean fit = module.fits() && !averageFresh;
		float scale = module.updateGradeScale(mc);
		if (!fog && (!module.grades() || scale <= 0.0F)) {
			return;
		}
		RenderTarget main = mc.getMainRenderTarget();
		prepare(main);
		Camera camera = mc.gameRenderer.getMainCamera();
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float fov = Access.getFov(mc.gameRenderer, camera, partialTick, true);
		float tanY = (float) Math.tan(Math.toRadians(fov) / 2.0);
		float tanX = tanY * main.width / (float) Math.max(1, main.height);
		float reach = mc.options.getEffectiveRenderDistance() * 16.0F;
		float start = module.fogStartFraction() * reach;
		float end = Math.max(start + 1.0F, module.fogEndFraction() * reach);
		int tint = module.tint();
		float tintStrength = module.tintStrength() * scale;
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(config.slice(), Std140Builder.onStack(stack, CONFIG_SIZE)
					.putVec4(fog ? 1.0F : 0.0F, start, end, GameRenderer.PROJECTION_Z_NEAR)
					.putVec4(mc.gameRenderer.getDepthFar(), tanX, tanY, 0.0F)
					.putVec4(ARGB.redFloat(tint), ARGB.greenFloat(tint), ARGB.blueFloat(tint), tintStrength)
					.putVec4(module.warmthAmount() * scale, module.saturationAmount() * scale, module.contrastAmount() * scale,
							module.brightnessAmount() * scale)
					.putVec4(module.vignetteAmount() * scale, fit ? 1.0F : 0.0F, 0.0F, 0.0F)
					.get());
		}
		encoder.copyTextureToTexture(main.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd ambient lighting", main.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(AMBIENT);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform(CONFIG, config);
			pass.bindTexture("InSampler", scene.getColorTextureView(), sampler);
			pass.bindTexture("SkySampler", sky.getColorTextureView(), sampler);
			pass.bindTexture("DepthSampler", main.getDepthTextureView(), sampler);
			pass.bindTexture("AvgSampler", averages[averageIndex].getColorTextureView(), sampler);
			pass.draw(0, 3);
		}
	}

	private static void prepare(RenderTarget main) {
		int width = main.width;
		int height = main.height;
		if (scene == null) {
			scene = new TextureTarget("Frayd ambient scene", width, height, false);
			sky = new TextureTarget("Frayd ambient sky", width, height, false);
			averages[0] = new TextureTarget("Frayd ambient average A", 1, 1, false);
			averages[1] = new TextureTarget("Frayd ambient average B", 1, 1, false);
			config = RenderSystem.getDevice().createBuffer(() -> "Frayd ambient config", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
					CONFIG_SIZE);
			averageConfig = RenderSystem.getDevice().createBuffer(() -> "Frayd ambient average config",
					GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, CONFIG_SIZE);
			averageFresh = true;
		} else if (scene.width != width || scene.height != height) {
			scene.resize(width, height);
			sky.resize(width, height);
		}
	}
}
