package com.dev.client.config;

import com.dev.Frayd;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public final class LootedStructures {
	public static final long UNKNOWN_TIME = 0L;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "looted_structures.json";

	private static String server;
	private static volatile Map<String, Long> looted = new ConcurrentHashMap<>();
	private static volatile int version;

	private LootedStructures() {
	}

	public static void ensure(String serverKey) {
		if (!Objects.equals(server, serverKey)) {
			load(serverKey);
		}
	}

	public static void load(String serverKey) {
		server = serverKey;
		Map<String, Long> loaded = new ConcurrentHashMap<>();
		looted = loaded;
		version++;
		if (serverKey == null) {
			return;
		}
		JsonElement saved = read().get(serverKey);
		if (saved != null && saved.isJsonArray()) {
			for (JsonElement element : saved.getAsJsonArray()) {
				if (element.isJsonPrimitive()) {
					loaded.put(element.getAsString(), UNKNOWN_TIME);
				}
			}
		} else if (saved != null && saved.isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : saved.getAsJsonObject().entrySet()) {
				long time = entry.getValue().isJsonPrimitive() ? entry.getValue().getAsLong() : UNKNOWN_TIME;
				loaded.put(entry.getKey(), time);
			}
		}
	}

	public static int version() {
		return version;
	}

	public static boolean contains(String key) {
		return looted.containsKey(key);
	}

	public static Long lootedAt(String key) {
		return looted.get(key);
	}

	public static Map<String, Long> all() {
		return Map.copyOf(looted);
	}

	public static boolean add(String key) {
		if (looted.putIfAbsent(key, System.currentTimeMillis()) != null) {
			return false;
		}
		version++;
		save();
		return true;
	}

	public static boolean remove(String key) {
		if (looted.remove(key) == null) {
			return false;
		}
		version++;
		save();
		return true;
	}

	public static int clear() {
		int count = looted.size();
		looted = new ConcurrentHashMap<>();
		version++;
		save();
		return count;
	}

	public static int size() {
		return looted.size();
	}

	private static void save() {
		if (server == null) {
			return;
		}
		JsonObject all = read();
		JsonObject entries = new JsonObject();
		looted.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> entries.addProperty(entry.getKey(), entry.getValue()));
		all.add(server, entries);
		Path file = FraydPaths.folder().resolve(FILE);
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(all, writer);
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
}
