package com.dev.client.text;

import com.dev.Frayd;
import com.dev.client.config.FraydPaths;
import com.dev.client.hud.HudSettings;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class Lang {
	private static final String BUNDLED = "/assets/frayd/translations/";
	private static final String FOLDER = "translations";

	private static Language loaded;
	private static Map<String, String> table = Map.of();
	private static boolean loading;

	private Lang() {
	}

	public static String get(String english) {
		if (english == null || english.isEmpty()) {
			return english;
		}
		Map<String, String> current = table();
		if (current.isEmpty()) {
			return english;
		}
		return current.getOrDefault(english, english);
	}

	public static String get(String context, String english) {
		if (english == null || english.isEmpty()) {
			return english;
		}
		Map<String, String> current = table();
		if (current.isEmpty()) {
			return english;
		}
		if (context != null) {
			String specific = current.get(context + "/" + english);
			if (specific != null) {
				return specific;
			}
		}
		return current.getOrDefault(english, english);
	}

	public static void reload() {
		loaded = null;
	}

	private static Map<String, String> table() {
		if (loading) {
			return Map.of();
		}
		Language language = HudSettings.LANGUAGE.get();
		if (language != loaded) {
			loading = true;
			try {
				loaded = language;
				table = language.file() == null ? Map.of() : load(language.file());
			} finally {
				loading = false;
			}
		}
		return table;
	}

	private static Map<String, String> load(String name) {
		Map<String, String> out = new HashMap<>();
		try (InputStream stream = Lang.class.getResourceAsStream(BUNDLED + name + ".json")) {
			if (stream != null) {
				try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
					read(JsonParser.parseReader(reader), out);
				}
			}
		} catch (Exception e) {
			Frayd.LOGGER.warn("Failed to read the bundled " + name + " translation", e);
		}
		Path override = FraydPaths.folder().resolve(FOLDER).resolve(name + ".json");
		if (Files.exists(override)) {
			try (Reader reader = Files.newBufferedReader(override, StandardCharsets.UTF_8)) {
				read(JsonParser.parseReader(reader), out);
			} catch (Exception e) {
				Frayd.LOGGER.warn("Failed to read " + override, e);
			}
		}
		return Map.copyOf(out);
	}

	private static void read(JsonElement root, Map<String, String> out) {
		if (!root.isJsonObject()) {
			return;
		}
		JsonObject object = root.getAsJsonObject();
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			if (entry.getValue().isJsonPrimitive()) {
				String value = entry.getValue().getAsString();
				if (value.isEmpty() || !value.isBlank()) {
					out.put(entry.getKey(), value);
				}
			}
		}
	}
}
