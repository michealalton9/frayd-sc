package com.dev.client.config;

import com.dev.Frayd;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public final class MapBases {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "map_bases.json";
	private static final int MERGE_DISTANCE = 48;

	private static String server;
	private static final Map<String, Base> BASES = new ConcurrentHashMap<>();
	private static volatile int version;

	private MapBases() {
	}

	public static void ensure(String serverKey) {
		if (Objects.equals(server, serverKey)) {
			return;
		}
		server = serverKey;
		BASES.clear();
		version++;
		if (serverKey == null) {
			return;
		}
		JsonElement saved = read().get(serverKey);
		if (saved == null || !saved.isJsonObject()) {
			return;
		}
		for (Map.Entry<String, JsonElement> entry : saved.getAsJsonObject().entrySet()) {
			if (!entry.getValue().isJsonObject()) {
				continue;
			}
			JsonObject object = entry.getValue().getAsJsonObject();
			try {
				List<String> reasons = new ArrayList<>();
				JsonElement array = object.get("reasons");
				if (array != null && array.isJsonArray()) {
					for (JsonElement reason : array.getAsJsonArray()) {
						reasons.add(reason.getAsString());
					}
				}
				Long looted = object.has("looted") ? object.get("looted").getAsLong() : null;
				Base base = new Base(object.get("dimension").getAsString(), object.get("x").getAsInt(), object.get("y").getAsInt(),
						object.get("z").getAsInt(), object.get("score").getAsFloat(), List.copyOf(reasons),
						object.has("griefed") && object.get("griefed").getAsBoolean(), object.has("time") ? object.get("time").getAsLong() : 0L, looted);
				BASES.put(base.key(), base);
			} catch (RuntimeException ignored) {
			}
		}
	}

	public static int version() {
		return version;
	}

	public static List<Base> all() {
		return List.copyOf(BASES.values());
	}

	public static Base get(String key) {
		return BASES.get(key);
	}

	public static void record(String dimension, int x, int y, int z, float score, List<String> reasons, boolean griefed) {
		if (server == null) {
			return;
		}
		Base near = null;
		for (Base base : BASES.values()) {
			if (base.dimension().equals(dimension) && Math.abs(base.x() - x) <= MERGE_DISTANCE && Math.abs(base.z() - z) <= MERGE_DISTANCE) {
				near = base;
				break;
			}
		}
		if (near != null) {
			if (score < near.score() + 1.0F) {
				return;
			}
			BASES.remove(near.key());
			Base updated = new Base(dimension, x, y, z, score, List.copyOf(reasons), griefed, near.time(), near.looted());
			BASES.put(updated.key(), updated);
		} else {
			Base base = new Base(dimension, x, y, z, score, List.copyOf(reasons), griefed, System.currentTimeMillis(), null);
			BASES.put(base.key(), base);
		}
		version++;
		save();
	}

	public static void setLooted(String key, boolean looted) {
		Base base = BASES.get(key);
		if (base == null || (base.looted() != null) == looted) {
			return;
		}
		BASES.put(key, new Base(base.dimension(), base.x(), base.y(), base.z(), base.score(), base.reasons(), base.griefed(), base.time(),
				looted ? System.currentTimeMillis() : null));
		version++;
		save();
	}

	public static void remove(String key) {
		if (BASES.remove(key) != null) {
			version++;
			save();
		}
	}

	private static void save() {
		if (server == null) {
			return;
		}
		JsonObject root = read();
		JsonObject entries = new JsonObject();
		BASES.values().stream().sorted((a, b) -> a.key().compareTo(b.key())).forEach(base -> {
			JsonObject object = new JsonObject();
			object.addProperty("dimension", base.dimension());
			object.addProperty("x", base.x());
			object.addProperty("y", base.y());
			object.addProperty("z", base.z());
			object.addProperty("score", base.score());
			JsonArray reasons = new JsonArray();
			base.reasons().forEach(reasons::add);
			object.add("reasons", reasons);
			object.addProperty("griefed", base.griefed());
			object.addProperty("time", base.time());
			if (base.looted() != null) {
				object.addProperty("looted", base.looted());
			}
			entries.add(base.key(), object);
		});
		root.add(server, entries);
		Path file = FraydPaths.folder().resolve(FILE);
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(root, writer);
			}
		} catch (IOException e) {
			Frayd.LOGGER.warn("Failed to save " + FILE, e);
		}
	}

	private static JsonObject read() {
		Path file = FraydPaths.folder().resolve(FILE);
		if (!Files.exists(file)) {
			return new JsonObject();
		}
		try (Reader reader = Files.newBufferedReader(file)) {
			JsonElement root = JsonParser.parseReader(reader);
			return root.isJsonObject() ? root.getAsJsonObject() : new JsonObject();
		} catch (Exception e) {
			Frayd.LOGGER.warn("Failed to read " + FILE, e);
			return new JsonObject();
		}
	}

	public record Base(String dimension, int x, int y, int z, float score, List<String> reasons, boolean griefed, long time, Long looted) {
		public String key() {
			return this.dimension + "|" + this.x + "," + this.z;
		}
	}
}
