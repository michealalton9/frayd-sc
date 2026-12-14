package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.List;
import java.util.function.Supplier;

public class ChoiceSetting extends Setting<String> {
	private final Supplier<List<String>> options;
	private final String emptyLabel;

	public ChoiceSetting(String name, Supplier<List<String>> options, String emptyLabel) {
		super(name, "");
		this.options = options;
		this.emptyLabel = emptyLabel;
	}

	public List<String> options() {
		return this.options.get();
	}

	public String label() {
		return this.value.isEmpty() ? this.emptyLabel : this.value;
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
