package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.function.Consumer;

public class EnumSetting<E extends Enum<E>> extends Setting<E> {
	private final E[] values;
	private Consumer<E> onPick;

	public EnumSetting(String name, E defaultValue) {
		super(name, defaultValue);
		this.values = defaultValue.getDeclaringClass().getEnumConstants();
	}

	public EnumSetting<E> onPick(Consumer<E> onPick) {
		this.onPick = onPick;
		return this;
	}

	public void pick(E value) {
		set(value);
		if (this.onPick != null) {
			this.onPick.accept(value);
		}
	}

	public E[] values() {
		return this.values.clone();
	}

	public void cycle(int direction) {
		int index = Math.floorMod(get().ordinal() + direction, this.values.length);
		set(this.values[index]);
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(get().name());
	}

	@Override
	public void fromJson(JsonElement json) {
		if (!json.isJsonPrimitive()) {
			return;
		}
		String name = json.getAsString();
		for (E value : this.values) {
			if (value.name().equals(name)) {
				set(value);
				return;
			}
		}
	}
}
