package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.BooleanSetting;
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
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.system.MemoryStack;

import java.util.OptionalInt;

public class MotionBlur extends Module {
	private static final String CONFIG = "BlurConfig";
	private static final int CONFIG_SIZE = 160;
	private static final float REFERENCE_FRAME = 1.0F / 60.0F;
	private static final float MAX_SHUTTER = 4.0F;
	private static final double RESET_DISTANCE = 8.0;
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
			.withLocation(Frayd.id("pipeline/motion_blur"))
			.withVertexShader("core/screenquad")
			.withFragmentShader(Frayd.id("post/motion_blur"))
			.withSampler("InSampler")
			.withSampler("DepthSampler")
			.withSampler("HistorySampler")
			.withUniform(CONFIG, UniformType.UNIFORM_BUFFER)
			.build();

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.CAMERA));
	private final NumberSetting strength = register(new NumberSetting("Strength", 50, 1, 100, 1, "%"));
	private final NumberSetting samples = register(new NumberSetting("Samples", 12, 4, 32, 1, ""));
	private final NumberSetting maxBlur = register(new NumberSetting("Max Blur", 6, 1, 20, 1, "%"));
	private final BooleanSetting blurMovement = register(new BooleanSetting("Blur Movement", true));

	private static TextureTarget scene;
	private static TextureTarget history;
	private static GpuBuffer config;
	private static Matrix4f previousViewProj;
	private static Vec3 previousPosition;
	private static ClientLevel previousLevel;
	private static boolean historyReady;
	private static long lastNanos;

	public MotionBlur() {
		super("Motion Blur", Category.WORLD,
				"Blurs the world as you turn and move, like a camera's shutter. Camera follows the motion exactly; Classic is the old blended-frames look. "
						+ "Not moved by StreamBypass.");
		this.samples.visibleWhen(() -> this.mode.get() == Mode.CAMERA);
		this.maxBlur.visibleWhen(() -> this.mode.get() == Mode.CAMERA);
		this.blurMovement.visibleWhen(() -> this.mode.get() == Mode.CAMERA);
	}

	public static void register() {
		RenderPipelines.register(PIPELINE);
	}

	@Override
	protected void onDisable() {
		forget();
	}

	private static void forget() {
		previousViewProj = null;
		previousPosition = null;
		previousLevel = null;
		historyReady = false;
		lastNanos = 0L;
	}

	public static void endMain(Minecraft mc) {
		MotionBlur module = ModuleManager.get(MotionBlur.class);
		if (!module.isEnabled() || mc.level == null || AmbientLighting.irisShaders()) {
			return;
		}
		long now = System.nanoTime();
		float frame = lastNanos == 0L ? REFERENCE_FRAME : Math.max(0.001F, Math.min(0.1F, (now - lastNanos) / 1.0E9F));
		lastNanos = now;
		RenderTarget main = mc.getMainRenderTarget();
		prepare(main);
		if (module.mode.get() == Mode.CLASSIC) {
			module.classic(main, frame);
		} else {
			module.camera(mc, main, frame);
		}
	}

	private void classic(RenderTarget main, float frame) {
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		if (!historyReady) {
			encoder.copyTextureToTexture(main.getColorTexture(), history.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
			historyReady = true;
			return;
		}
		float keep = (float) Math.pow(this.strength.get().floatValue() / 100.0F * 0.85F, frame / REFERENCE_FRAME);
		write(encoder, new Matrix4f(), new Matrix4f(), Vec3.ZERO, 0.0F, keep, 0, 0.0F, 1.0F);
		draw(encoder, main);
		encoder.copyTextureToTexture(main.getColorTexture(), history.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
	}

	private void camera(Minecraft mc, RenderTarget main, float frame) {
		historyReady = false;
		Camera camera = mc.gameRenderer.getMainCamera();
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float fov = Access.getFov(mc.gameRenderer, camera, partialTick, true);
		Matrix4f viewRotation = new Matrix4f().rotation(new Quaternionf(camera.rotation()).conjugate());
		Matrix4f viewProj = mc.gameRenderer.getProjectionMatrix(fov).mul(viewRotation);
		Vec3 position = camera.position();
		Matrix4f previous = previousViewProj;
		Vec3 previousAt = previousPosition;
		boolean fresh = previous == null || previousLevel != mc.level || previousAt.distanceTo(position) > RESET_DISTANCE;
		previousViewProj = viewProj;
		previousPosition = position;
		previousLevel = mc.level;
		if (fresh) {
			return;
		}
		float shutter = Math.min(MAX_SHUTTER, this.strength.get().floatValue() / 100.0F * REFERENCE_FRAME / frame);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		write(encoder, new Matrix4f(viewProj).invert(), previous, position.subtract(previousAt), this.blurMovement.get() ? 1.0F : 0.0F,
				shutter, this.samples.get().intValue(), this.maxBlur.get().floatValue() / 100.0F, 0.0F);
		draw(encoder, main);
	}

	private static void write(CommandEncoder encoder, Matrix4f inverse, Matrix4f previous, Vec3 delta, float useDelta, float amount,
			int sampleCount, float limit, float classic) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			encoder.writeToBuffer(config.slice(), Std140Builder.onStack(stack, CONFIG_SIZE)
					.putMat4f(inverse)
					.putMat4f(previous)
					.putVec4((float) delta.x, (float) delta.y, (float) delta.z, useDelta)
					.putVec4(amount, Math.max(2, sampleCount), limit, classic)
					.get());
		}
	}

	private static void draw(CommandEncoder encoder, RenderTarget main) {
		encoder.copyTextureToTexture(main.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
		try (RenderPass pass = encoder.createRenderPass(() -> "Frayd motion blur", main.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(PIPELINE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform(CONFIG, config);
			pass.bindTexture("InSampler", scene.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.bindTexture("DepthSampler", main.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.bindTexture("HistorySampler", history.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.draw(0, 3);
		}
	}

	private static void prepare(RenderTarget main) {
		if (scene == null) {
			scene = new TextureTarget("Frayd motion blur scene", main.width, main.height, false);
			history = new TextureTarget("Frayd motion blur history", main.width, main.height, false);
			config = RenderSystem.getDevice().createBuffer(() -> "Frayd motion blur config", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
					CONFIG_SIZE);
		} else if (scene.width != main.width || scene.height != main.height) {
			scene.resize(main.width, main.height);
			history.resize(main.width, main.height);
			historyReady = false;
		}
	}

	public enum Mode {
		CAMERA("Camera"),
		CLASSIC("Classic");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
