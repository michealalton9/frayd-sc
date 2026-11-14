package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

public class HeaderSetting extends Setting<Void> {
	public HeaderSetting(String name) {
		super(name, null);
	}

	@Override
	public boolean isSaved() {
		return false;
	}

	@Override
	public JsonElement toJson() {
		return JsonNull.INSTANCE;
	}

	@Override
	public void fromJson(JsonElement json) {
	}
}
