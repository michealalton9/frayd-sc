package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;

public class Fullbright extends Module {
	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.GAMMA));
	private final NumberSetting brightness = register(new NumberSetting("Brightness", 1000, 100, 1600, 50, "%"));

	public Fullbright() {
		super("Fullbright", Category.RENDER, "Lights everything up, even in caves and at night.");
		this.brightness.visibleWhen(() -> this.mode.get() == Mode.GAMMA);
	}

	public boolean isNightVisionActive() {
		return isEnabled() && this.mode.get() == Mode.NIGHT_VISION;
	}

	public boolean isGammaActive() {
		return isEnabled() && this.mode.get() == Mode.GAMMA;
	}

	public double gamma() {
		return this.brightness.get() / 100.0;
	}

	public enum Mode {
		NIGHT_VISION("Night Vision"),
		GAMMA("Gamma");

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
