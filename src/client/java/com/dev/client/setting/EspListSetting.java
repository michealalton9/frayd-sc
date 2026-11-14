package com.dev.client.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public class EspListSetting<T> extends RegistryListSetting<T> {
	private final Map<T, Entry> entries = new HashMap<>();
	private final int color;
	private final EspLook defaultLook;
	private final boolean blocks;
	private BooleanSupplier whitelist = () -> true;

	public EspListSetting(String name, Registry<T> registry, Predicate<T> allowed, Set<T> defaults, int color, boolean blocks) {
		super(name, registry, allowed, defaults);
		this.color = color;
		this.blocks = blocks;
		this.defaultLook = new EspLook(color, blocks);
		sync();
	}

	public EspListSetting<T> whitelistWhen(BooleanSupplier whitelist) {
		this.whitelist = whitelist;
		return this;
	}

	public boolean isWhitelist() {
		return this.whitelist.getAsBoolean();
	}

	public boolean isEnabled(T value) {
		Entry entry = this.entries.get(value);
		return entry != null && entry.enabled;
	}

	public void setEnabled(T value, boolean enabled) {
		Entry entry = this.entries.get(value);
		if (entry != null) {
			entry.enabled = enabled;
		}
	}

	public EspLook look(T value) {
		Entry entry = this.entries.get(value);
		return entry != null ? entry.look : this.defaultLook;
	}

	public EspLook defaultLook() {
		return this.defaultLook;
	}

	public Set<T> active() {
		Set<T> active = new HashSet<>();
		this.entries.forEach((value, entry) -> {
			if (entry.enabled) {
				active.add(value);
			}
		});
		return Set.copyOf(active);
	}

	@Override
	public void set(Set<T> value) {
		super.set(value);
		sync();
	}

	private void sync() {
		this.entries.keySet().retainAll(get());
		for (T value : get()) {
			this.entries.computeIfAbsent(value, key -> new Entry(true, new EspLook(this.color, this.blocks)));
		}
	}

	@Override
	public JsonElement toJson() {
		JsonArray list = new JsonArray();
		get().stream().sorted(Comparator.comparing(value -> registry().getKey(value).toString())).forEach(value -> {
			Entry entry = this.entries.get(value);
			JsonObject json = new JsonObject();
			json.addProperty("id", registry().getKey(value).toString());
			json.addProperty("enabled", entry == null || entry.enabled);
			json.add("look", entry != null ? entry.look.toJson() : new JsonObject());
			list.add(json);
		});
		JsonObject root = new JsonObject();
		root.add("entries", list);
		root.add("default", this.defaultLook.toJson());
		return root;
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonArray()) {
			super.fromJson(json);
			return;
		}
		if (!json.isJsonObject()) {
			return;
		}
		JsonObject root = json.getAsJsonObject();
		if (root.has("default") && root.get("default").isJsonObject()) {
			this.defaultLook.fromJson(root.getAsJsonObject("default"));
		}
		JsonArray list = root.has("entries") && root.get("entries").isJsonArray() ? root.getAsJsonArray("entries") : new JsonArray();
		Map<T, JsonObject> saved = new HashMap<>();
		for (JsonElement element : list) {
			if (!element.isJsonObject() || !element.getAsJsonObject().has("id")) {
				continue;
			}
			JsonObject entry = element.getAsJsonObject();
			Identifier id = Identifier.tryParse(entry.get("id").getAsString());
			if (id != null) {
				registry().getOptional(id).filter(this::allows).ifPresent(value -> saved.put(value, entry));
			}
		}
		set(Set.copyOf(saved.keySet()));
		saved.forEach((value, entry) -> {
			Entry target = this.entries.get(value);
			target.enabled = !entry.has("enabled") || entry.get("enabled").getAsBoolean();
			if (entry.has("look") && entry.get("look").isJsonObject()) {
				target.look.fromJson(entry.getAsJsonObject("look"));
			}
		});
	}

	private static final class Entry {
		private boolean enabled;
		private final EspLook look;

		private Entry(boolean enabled, EspLook look) {
			this.enabled = enabled;
			this.look = look;
		}
	}
}
