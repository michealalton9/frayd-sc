package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

public class KeybindSetting extends Setting<Integer> {
	public static final int NONE = GLFW.GLFW_KEY_UNKNOWN;

	public KeybindSetting(String name) {
		this(name, NONE);
	}

	public KeybindSetting(String name, int defaultKey) {
		super(name, defaultKey);
	}

	public boolean isBound() {
		return get() != NONE;
	}

	public void clear() {
		set(NONE);
	}

	public String keyName() {
		return isBound() ? InputConstants.Type.KEYSYM.getOrCreate(get()).getDisplayName().getString() : "[?]";
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(get());
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
			set(json.getAsInt());
		}
	}
}
