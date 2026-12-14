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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BaseFinds {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "base_finds.json";

	private BaseFinds() {
	}

	public static Map<String, Saved> load(String server, String dimension) {
		Map<String, Saved> out = new HashMap<>();
		JsonObject byDimension = object(read(), server);
		JsonObject chunks = byDimension == null ? null : object(byDimension, dimension);
		if (chunks == null) {
			return out;
		}
		for (Map.Entry<String, JsonElement> entry : chunks.entrySet()) {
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
				out.put(entry.getKey(), new Saved(object.get("score").getAsFloat(), object.get("y").getAsInt(), reasons,
						object.has("griefed") && object.get("griefed").getAsBoolean(), object.has("time") ? object.get("time").getAsLong() : 0L));
			} catch (RuntimeException ignored) {
			}
		}
		return out;
	}

	public static void save(String server, String dimension, Map<String, Saved> finds) {
		JsonObject root = read();
		JsonObject byDimension = object(root, server);
		if (byDimension == null) {
			byDimension = new JsonObject();
			root.add(server, byDimension);
		}
		JsonObject chunks = new JsonObject();
		for (Map.Entry<String, Saved> entry : finds.entrySet()) {
			Saved saved = entry.getValue();
			JsonObject object = new JsonObject();
			object.addProperty("score", saved.score());
			object.addProperty("y", saved.y());
			JsonArray reasons = new JsonArray();
			saved.reasons().forEach(reasons::add);
			object.add("reasons", reasons);
			object.addProperty("griefed", saved.griefed());
			object.addProperty("time", saved.time());
			chunks.add(entry.getKey(), object);
		}
		byDimension.add(dimension, chunks);
		write(root);
	}

	public static void clear(String server) {
		JsonObject root = read();
		if (root.remove(server) != null) {
			write(root);
		}
	}

	private static JsonObject object(JsonObject parent, String key) {
		JsonElement element = parent.get(key);
		return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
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

	private static void write(JsonObject root) {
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

	public record Saved(float score, int y, List<String> reasons, boolean griefed, long time) {
	}
}
