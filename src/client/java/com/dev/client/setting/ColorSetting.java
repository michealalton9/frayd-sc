package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class ColorSetting extends Setting<Integer> {
	private boolean opaque;

	public ColorSetting(String name, int defaultArgb) {
		super(name, defaultArgb);
	}

	public ColorSetting opaque() {
		this.opaque = true;
		return this;
	}

	public boolean isOpaque() {
		return this.opaque;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(String.format("#%08X", get()));
	}

	@Override
	public void fromJson(JsonElement json) {
		if (!json.isJsonPrimitive()) {
			return;
		}
		String hex = json.getAsString();
		if (hex.startsWith("#") && hex.length() == 9) {
			try {
				set((int) Long.parseLong(hex.substring(1), 16));
			} catch (NumberFormatException ignored) {
			}
		}
	}
}
