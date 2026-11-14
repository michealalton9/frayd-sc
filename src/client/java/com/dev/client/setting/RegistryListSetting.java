package com.dev.client.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

public class RegistryListSetting<T> extends Setting<Set<T>> {
	private final Registry<T> registry;
	private final Predicate<T> allowed;

	public RegistryListSetting(String name, Registry<T> registry, Predicate<T> allowed, Set<T> defaults) {
		super(name, Set.copyOf(defaults));
		this.registry = registry;
		this.allowed = allowed;
	}

	public Registry<T> registry() {
		return this.registry;
	}

	public boolean allows(T value) {
		return this.allowed.test(value);
	}

	public boolean contains(T value) {
		return get().contains(value);
	}

	public void toggle(T value) {
		Set<T> values = new HashSet<>(get());
		if (!values.remove(value)) {
			values.add(value);
		}
		set(Set.copyOf(values));
	}

	public void clear() {
		set(Set.of());
	}

	@Override
	public JsonElement toJson() {
		JsonArray array = new JsonArray();
		get().stream().map(value -> this.registry.getKey(value).toString()).sorted().forEach(array::add);
		return array;
	}

	@Override
	public void fromJson(JsonElement json) {
		if (!json.isJsonArray()) {
			return;
		}
		Set<T> values = new HashSet<>();
		for (JsonElement element : json.getAsJsonArray()) {
			Identifier id = element.isJsonPrimitive() ? Identifier.tryParse(element.getAsString()) : null;
			if (id != null) {
				this.registry.getOptional(id).filter(this.allowed).ifPresent(values::add);
			}
		}
		set(Set.copyOf(values));
	}
}
