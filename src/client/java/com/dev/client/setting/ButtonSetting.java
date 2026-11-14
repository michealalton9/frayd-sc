package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

public class ButtonSetting extends Setting<Void> {
	private final Runnable action;

	public ButtonSetting(String name, Runnable action) {
		super(name, null);
		this.action = action;
	}

	public void press() {
		this.action.run();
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
