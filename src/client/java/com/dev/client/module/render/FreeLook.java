package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.MouseSteps;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

public class FreeLook extends Module {
	private static final double TURN_SCALE = 0.15;
	private static final double MAX_FRAME_SECONDS = 0.1;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.FREE_CAMERA));
	private final BooleanSetting arrowKeys = register(new BooleanSetting("Arrow Keys", true));
	private final NumberSetting arrowSpeed = register(new NumberSetting("Arrow Speed", 150, 30, 360, 10, "°/s"));

	private final MouseSteps mouseSteps = new MouseSteps();
	private boolean active;
	private float cameraYaw;
	private float cameraPitch;
	private long lastFrameNanos;

	public FreeLook() {
		super("FreeLook", Category.RENDER, "Look around freely in third person while your player keeps facing the same way.");
		this.arrowSpeed.visibleWhen(this.arrowKeys::get);
	}

	public void frame(Minecraft mc) {
		long now = System.nanoTime();
		double seconds = this.lastFrameNanos == 0 ? 0.0 : Math.min((now - this.lastFrameNanos) / 1.0E9, MAX_FRAME_SECONDS);
		this.lastFrameNanos = now;
		LocalPlayer player = mc.player;
		boolean active = isEnabled() && player != null && !mc.options.getCameraType().isFirstPerson()
				&& !ModuleManager.get(Freecam.class).isActive();
		if (active && !this.active) {
			this.cameraYaw = player.getYRot();
			this.cameraPitch = player.getXRot();
			this.mouseSteps.reset();
		}
		this.active = active;
		if (!active || !this.arrowKeys.get() || mc.screen != null) {
			return;
		}
		Window window = mc.getWindow();
		int horizontal = (held(window, GLFW.GLFW_KEY_RIGHT) ? 1 : 0) - (held(window, GLFW.GLFW_KEY_LEFT) ? 1 : 0);
		int vertical = (held(window, GLFW.GLFW_KEY_DOWN) ? 1 : 0) - (held(window, GLFW.GLFW_KEY_UP) ? 1 : 0);
		if (horizontal != 0 || vertical != 0) {
			double degrees = this.arrowSpeed.get() * seconds;
			this.mouseSteps.turn(mc, player, horizontal * degrees, vertical * degrees);
		}
	}

	public boolean isActive() {
		return this.active;
	}

	public boolean capturesMouse() {
		return this.active && this.mode.get() == Mode.FREE_CAMERA;
	}

	public void turn(double yRot, double xRot) {
		this.cameraYaw += (float) (yRot * TURN_SCALE);
		this.cameraPitch = Mth.clamp(this.cameraPitch + (float) (xRot * TURN_SCALE), -90.0F, 90.0F);
	}

	public float cameraYaw() {
		return this.cameraYaw;
	}

	public float cameraPitch() {
		return this.cameraPitch;
	}

	private static boolean held(Window window, int key) {
		return InputConstants.isKeyDown(window, key);
	}

	public enum Mode {
		FREE_CAMERA("Free Camera"),
		LOCKED_CAMERA("Locked Camera");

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
