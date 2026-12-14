package com.dev.client.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.Predicate;

public class EspListSetting<T> extends RegistryListSetting<T> {
	private static final int HUE_TRIES = 32;
	private static final Random RANDOM = new Random();

	private final Map<T, Entry> entries = new HashMap<>();
	private final int color;
	private final EspLook defaultLook;
	private final IntFunction<EspLook> looks;
	private BooleanSupplier whitelist = () -> true;
	private boolean randomColors;

	public EspListSetting(String name, Registry<T> registry, Predicate<T> allowed, Set<T> defaults, int color, boolean blocks) {
		this(name, registry, allowed, defaults, color, value -> new EspLook(value, blocks));
	}

	public EspListSetting(String name, Registry<T> registry, Predicate<T> allowed, Set<T> defaults, int color, IntFunction<EspLook> looks) {
		super(name, registry, allowed, defaults);
		this.color = color;
		this.looks = looks;
		this.defaultLook = looks.apply(color);
		sync();
	}

	public EspListSetting<T> randomColors() {
		this.randomColors = true;
		return this;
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
			if (!this.entries.containsKey(value)) {
				this.entries.put(value, new Entry(true, this.looks.apply(this.randomColors ? distinctColor() : this.color)));
			}
		}
	}

	private int distinctColor() {
		List<Float> used = new ArrayList<>();
		for (Entry entry : this.entries.values()) {
			used.add(hue(entry.look.rgb()));
		}
		float best = RANDOM.nextFloat();
		float bestGap = -1.0F;
		for (int i = 0; i < HUE_TRIES; i++) {
			float hue = RANDOM.nextFloat();
			float gap = 1.0F;
			for (float other : used) {
				float distance = Math.abs(hue - other);
				gap = Math.min(gap, Math.min(distance, 1.0F - distance));
			}
			if (gap > bestGap) {
				bestGap = gap;
				best = hue;
			}
		}
		return Mth.hsvToRgb(best, 0.7F + RANDOM.nextFloat() * 0.25F, 0.9F + RANDOM.nextFloat() * 0.1F);
	}

	private static float hue(int rgb) {
		float red = (rgb >> 16 & 0xFF) / 255.0F;
		float green = (rgb >> 8 & 0xFF) / 255.0F;
		float blue = (rgb & 0xFF) / 255.0F;
		float max = Math.max(red, Math.max(green, blue));
		float min = Math.min(red, Math.min(green, blue));
		float delta = max - min;
		if (delta <= 0.0F) {
			return 0.0F;
		}
		float hue;
		if (max == red) {
			hue = ((green - blue) / delta) % 6.0F;
		} else if (max == green) {
			hue = (blue - red) / delta + 2.0F;
		} else {
			hue = (red - green) / delta + 4.0F;
		}
		hue /= 6.0F;
		return hue < 0.0F ? hue + 1.0F : hue;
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
