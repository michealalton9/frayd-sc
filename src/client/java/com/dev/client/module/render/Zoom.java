package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.other.NoHack;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

public class Zoom extends Module {
	private static final double SCROLL_STEP = 1.15;
	private static final double SLOWEST_SECONDS = 1.5;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.TOGGLE));
	private final NumberSetting zoom = register(new NumberSetting("Zoom", 4, 1.5, 50, 0.5, "x"));
	private final BooleanSetting scroll = register(new BooleanSetting("Scroll To Zoom", true));
	private final EnumSetting<Ease> ease = register(new EnumSetting<>("Ease", Ease.EASE_OUT));
	private final NumberSetting speed = register(new NumberSetting("Speed", 5, 1, 10, 0.5, ""));
	private final NumberSetting sensitivityScale = register(new NumberSetting("Sensitivity Scale", 100, 0, 100, 5, "%"));

	private double current = 1.0;
	private double start = 1.0;
	private double target = 1.0;
	private long startNanos;
	private double lastSetting;

	public Zoom() {
		super("Zoom", Category.RENDER, "Zooms the camera in. Scroll to zoom further in or back out.");
		this.speed.visibleWhen(() -> this.ease.get() != Ease.SNAP);
	}

	@Override
	protected void onEnable() {
		this.lastSetting = this.zoom.get();
		moveTo(this.lastSetting);
	}

	@Override
	protected void onDisable() {
		moveTo(1.0);
	}

	@Override
	public boolean holdsKey() {
		return this.mode.get() == Mode.HOLD && getKeybind().get() != KeybindSetting.NONE;
	}

	public float fov(float original) {
		if (holdsKey() && !NoHack.isActive()) {
			Minecraft mc = Minecraft.getInstance();
			boolean held = mc.screen == null && InputConstants.isKeyDown(mc.getWindow(), getKeybind().get());
			if (held != isSwitchedOn()) {
				setEnabled(held);
			}
		}
		if (isEnabled() && this.zoom.get() != this.lastSetting) {
			this.lastSetting = this.zoom.get();
			moveTo(this.lastSetting);
		}
		advance();
		return this.current == 1.0 ? original : (float) (original / this.current);
	}

	public double sensitivity() {
		advance();
		return this.current <= 1.0 ? 1.0 : Math.pow(this.current, -this.sensitivityScale.get() / 100.0);
	}

	public boolean scroll(double amount) {
		if (!isEnabled() || !this.scroll.get() || amount == 0.0 || Minecraft.getInstance().screen != null) {
			return false;
		}
		moveTo(Math.max(1.0, this.target * Math.pow(SCROLL_STEP, amount)));
		return true;
	}

	private void moveTo(double value) {
		advance();
		this.start = this.current;
		this.target = value;
		this.startNanos = System.nanoTime();
		if (this.ease.get() == Ease.SNAP) {
			this.current = value;
		}
	}

	private void advance() {
		if (this.current == this.target) {
			return;
		}
		double duration = SLOWEST_SECONDS / this.speed.get();
		double progress = (System.nanoTime() - this.startNanos) / 1.0E9 / duration;
		if (this.ease.get() == Ease.SNAP || progress >= 1.0) {
			this.current = this.target;
		} else {
			this.current = this.start + (this.target - this.start) * this.ease.get().apply(progress);
		}
	}

	public enum Mode {
		TOGGLE("Toggle"),
		HOLD("Hold");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum Ease {
		SNAP("Snap"),
		EASE_IN("Ease In"),
		EASE_OUT("Ease Out"),
		EASE_IN_OUT("Ease In/Out");

		private final String label;

		Ease(String label) {
			this.label = label;
		}

		double apply(double t) {
			return switch (this) {
				case SNAP -> 1.0;
				case EASE_IN -> t * t * t;
				case EASE_OUT -> 1.0 - Math.pow(1.0 - t, 3);
				case EASE_IN_OUT -> t < 0.5 ? 4.0 * t * t * t : 1.0 - Math.pow(-2.0 * t + 2.0, 3) / 2.0;
			};
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
