package com.dev.client.setting;

import com.google.gson.JsonElement;

import java.util.Objects;
import java.util.function.BooleanSupplier;

public abstract class Setting<T> {
	private final String name;
	protected T value;
	private final T defaultValue;
	private BooleanSupplier active = () -> true;
	private BooleanSupplier visible = () -> true;

	protected Setting(String name, T defaultValue) {
		this.name = name;
		this.value = defaultValue;
		this.defaultValue = defaultValue;
	}

	public String getName() {
		return this.name;
	}

	public T get() {
		return this.value;
	}

	public void set(T value) {
		this.value = value;
	}

	public void reset() {
		set(this.defaultValue);
	}

	public boolean isDefault() {
		return Objects.equals(this.value, this.defaultValue);
	}

	public Setting<T> activeWhen(BooleanSupplier condition) {
		this.active = condition;
		return this;
	}

	public boolean isActive() {
		return this.active.getAsBoolean();
	}

	public void visibleWhen(BooleanSupplier condition) {
		this.visible = condition;
	}

	public boolean isVisible() {
		return this.visible.getAsBoolean();
	}

	public boolean isSaved() {
		return true;
	}

	public abstract JsonElement toJson();

	public abstract void fromJson(JsonElement json);
}
