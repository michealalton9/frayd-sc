package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class TextSetting extends Setting<String> {
	private final int maxLength;
	private boolean saved = true;

	public TextSetting(String name, String defaultValue, int maxLength) {
		super(name, defaultValue);
		this.maxLength = maxLength;
	}

	public TextSetting notSaved() {
		this.saved = false;
		return this;
	}

	public int maxLength() {
		return this.maxLength;
	}

	@Override
	public boolean isSaved() {
		return this.saved;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(this.value);
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonPrimitive()) {
			this.value = json.getAsString();
		}
	}
}
