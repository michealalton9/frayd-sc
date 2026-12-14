package com.dev.client.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class NameListSetting extends Setting<List<String>> {
	public static final int MAX_LENGTH = 16;
	public static final String ALLOWED = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_";

	public NameListSetting(String name) {
		super(name, List.of());
	}

	public boolean contains(String name) {
		for (String listed : this.value) {
			if (listed.equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	public boolean add(String name) {
		String trimmed = name.strip();
		if (trimmed.isEmpty() || trimmed.length() > MAX_LENGTH || contains(trimmed)) {
			return false;
		}
		List<String> next = new ArrayList<>(this.value);
		next.add(trimmed);
		next.sort(String.CASE_INSENSITIVE_ORDER);
		set(List.copyOf(next));
		return true;
	}

	public void remove(String name) {
		List<String> next = new ArrayList<>(this.value);
		next.removeIf(listed -> listed.equalsIgnoreCase(name));
		set(List.copyOf(next));
	}

	@Override
	public JsonElement toJson() {
		JsonArray array = new JsonArray();
		this.value.forEach(array::add);
		return array;
	}

	@Override
	public void fromJson(JsonElement json) {
		if (!json.isJsonArray()) {
			return;
		}
		List<String> names = new ArrayList<>();
		for (JsonElement element : json.getAsJsonArray()) {
			if (element.isJsonPrimitive()) {
				String name = element.getAsString().strip();
				if (!name.isEmpty() && names.stream().noneMatch(listed -> listed.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT)))) {
					names.add(name);
				}
			}
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		set(List.copyOf(names));
	}
}
