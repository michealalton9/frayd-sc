package com.dev.client.config;

import com.dev.Frayd;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.AutoBridger;
import com.dev.client.module.other.NoHack;
import com.dev.client.module.render.Freecam;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.setting.Setting;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class Presets {
	public static final int MAX_NAME_LENGTH = 24;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String EXTENSION = ".cfg";
	private static final List<Class<? extends Module>> SESSION_ONLY = List.of(AutoBridger.class, Freecam.class, NoHack.class);
	private static final List<Preset> PRESETS = new ArrayList<>();
	private static final Comparator<Preset> ORDER = Comparator.comparing(preset -> preset.name, String.CASE_INSENSITIVE_ORDER);
	private static final long STATUS_CHECK_MILLIS = 500;
	private static int version;
	private static String active;
	private static long statusCheckedAt;
	private static boolean modified;

	private Presets() {
	}

	public static List<Preset> all() {
		return Collections.unmodifiableList(PRESETS);
	}

	public static int version() {
		return version;
	}

	public static void create(String name) {
		String unique = uniqueName(name.strip());
		Preset preset = new Preset(unique, uniqueFile(unique), FraydConfig.snapshot(), System.currentTimeMillis());
		PRESETS.add(preset);
		PRESETS.sort(ORDER);
		write(preset);
		markActive(preset);
		changed();
	}

	public static void update(Preset preset) {
		preset.data = FraydConfig.snapshot();
		preset.savedAt = System.currentTimeMillis();
		write(preset);
		markActive(preset);
		changed();
	}

	public static String activeName() {
		return active;
	}

	public static void setActiveName(String name) {
		active = name;
		statusCheckedAt = 0;
	}

	public static void apply(Preset preset) {
		List<Boolean> sessionStates = SESSION_ONLY.stream().map(type -> ModuleManager.get(type).isSwitchedOn()).toList();
		JsonObject data = preset.data.deepCopy();
		if (storesKeybinds(data)) {
			resetKeybinds();
		}
		FraydConfig.apply(data);
		for (int i = 0; i < SESSION_ONLY.size(); i++) {
			ModuleManager.get(SESSION_ONLY.get(i)).setEnabled(sessionStates.get(i));
		}
		markActive(preset);
		changed();
	}

	public static void delete(Preset preset) {
		if (PRESETS.remove(preset)) {
			if (preset.name.equals(active)) {
				active = null;
			}
			try {
				Files.deleteIfExists(folder().resolve(preset.file));
			} catch (IOException e) {
				Frayd.LOGGER.warn("Failed to delete Frayd preset " + preset.file, e);
			}
			changed();
		}
	}

	public static Status status(Preset preset) {
		if (!preset.name.equals(active)) {
			return Status.NONE;
		}
		long now = System.currentTimeMillis();
		if (now - statusCheckedAt > STATUS_CHECK_MILLIS) {
			statusCheckedAt = now;
			modified = !covers(withoutSessionStates(preset.data.deepCopy()), withoutSessionStates(FraydConfig.snapshot()));
		}
		return modified ? Status.MODIFIED : Status.ACTIVE;
	}

	private static void markActive(Preset preset) {
		active = preset.name;
		statusCheckedAt = 0;
	}

	private static boolean storesKeybinds(JsonObject snapshot) {
		JsonObject modules = snapshot.getAsJsonObject("modules");
		if (modules == null) {
			return false;
		}
		for (Module module : ModuleManager.all()) {
			JsonObject entry = modules.getAsJsonObject(module.getName());
			JsonObject settings = entry == null ? null : entry.getAsJsonObject("settings");
			if (settings == null) {
				continue;
			}
			for (Setting<?> setting : module.getSettings()) {
				if (setting instanceof KeybindSetting && settings.has(setting.getName())) {
					return true;
				}
			}
		}
		return false;
	}

	private static void resetKeybinds() {
		for (Module module : ModuleManager.all()) {
			for (Setting<?> setting : module.getSettings()) {
				if (setting instanceof KeybindSetting) {
					setting.reset();
				}
			}
		}
	}

	private static JsonObject withoutSessionStates(JsonObject snapshot) {
		JsonObject modules = snapshot.getAsJsonObject("modules");
		if (modules != null) {
			for (Class<? extends Module> type : SESSION_ONLY) {
				JsonObject entry = modules.getAsJsonObject(ModuleManager.get(type).getName());
				if (entry != null) {
					entry.remove("enabled");
				}
			}
		}
		return snapshot;
	}

	private static boolean covers(JsonElement stored, JsonElement current) {
		if (stored.isJsonObject() && current != null && current.isJsonObject()) {
			JsonObject currentObject = current.getAsJsonObject();
			for (var entry : stored.getAsJsonObject().entrySet()) {
				JsonElement child = currentObject.get(entry.getKey());
				if (child != null && !covers(entry.getValue(), child)) {
					return false;
				}
			}
			return true;
		}
		return stored.equals(current);
	}

	public static void load() {
		try {
			Files.createDirectories(folder());
		} catch (IOException e) {
			Frayd.LOGGER.warn("Failed to create " + folder(), e);
		}
		moveOldFolder();
		List<Preset> loaded = new ArrayList<>();
		if (Files.isDirectory(folder())) {
			try (DirectoryStream<Path> files = Files.newDirectoryStream(folder(), "*" + EXTENSION)) {
				for (Path file : files) {
					if (!file.getFileName().toString().startsWith("._")) {
						read(file, loaded);
					}
				}
			} catch (IOException e) {
				Frayd.LOGGER.warn("Failed to list Frayd presets", e);
			}
		}
		PRESETS.clear();
		PRESETS.addAll(loaded);
		PRESETS.sort(ORDER);
		statusCheckedAt = 0;
		version++;
	}

	private static void moveOldFolder() {
		if (!Files.isDirectory(oldFolder())) {
			return;
		}
		try (DirectoryStream<Path> files = Files.newDirectoryStream(oldFolder(), "*" + EXTENSION)) {
			for (Path file : files) {
				Path target = folder().resolve(file.getFileName());
				if (!file.getFileName().toString().startsWith("._") && !Files.exists(target)) {
					Files.move(file, target);
				}
			}
		} catch (IOException e) {
			Frayd.LOGGER.warn("Failed to move Frayd presets out of " + oldFolder(), e);
		}
	}

	private static void read(Path file, List<Preset> loaded) {
		try (Reader reader = Files.newBufferedReader(file)) {
			JsonElement root = JsonParser.parseReader(reader);
			if (!root.isJsonObject()) {
				return;
			}
			JsonObject entry = root.getAsJsonObject();
			JsonObject data = entry.getAsJsonObject("data");
			if (entry.has("name") && data != null) {
				FraydConfig.renameOldModules(data);
				String name = entry.get("name").getAsString();
				String fileName = file.getFileName().toString();
				long savedAt = entry.has("savedAt") ? entry.get("savedAt").getAsLong() : 0;
				Preset preset = PRESETS.stream().filter(each -> each.file.equals(fileName)).findFirst().orElse(null);
				if (preset == null) {
					preset = new Preset(name, fileName, data, savedAt);
				} else {
					preset.name = name;
					preset.data = data;
					preset.savedAt = savedAt;
				}
				loaded.add(preset);
			}
		} catch (Exception e) {
			Frayd.LOGGER.warn("Failed to load Frayd preset " + file.getFileName(), e);
		}
	}

	private static Path folder() {
		return FraydPaths.folder();
	}

	private static Path oldFolder() {
		return FraydPaths.folder().resolve("presets");
	}

	private static void changed() {
		version++;
		FraydConfig.save();
	}

	private static void write(Preset preset) {
		JsonObject root = new JsonObject();
		root.addProperty("name", preset.name);
		root.addProperty("savedAt", preset.savedAt);
		root.add("data", preset.data);
		try {
			Files.createDirectories(folder());
			try (Writer writer = Files.newBufferedWriter(folder().resolve(preset.file))) {
				GSON.toJson(root, writer);
			}
		} catch (IOException e) {
			Frayd.LOGGER.warn("Failed to save Frayd preset " + preset.file, e);
		}
	}

	private static String uniqueFile(String name) {
		String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		if (base.isEmpty()) {
			base = "preset";
		}
		String candidate = base + EXTENSION;
		for (int n = 2; fileTaken(candidate); n++) {
			candidate = base + "_" + n + EXTENSION;
		}
		return candidate;
	}

	private static boolean fileTaken(String file) {
		return Files.exists(folder().resolve(file)) || PRESETS.stream().anyMatch(preset -> preset.file.equals(file));
	}

	private static String uniqueName(String name) {
		String base = name.isEmpty() ? "Preset " + (PRESETS.size() + 1) : name;
		String candidate = base;
		for (int n = 2; exists(candidate); n++) {
			candidate = base + " (" + n + ")";
		}
		return candidate;
	}

	private static boolean exists(String name) {
		return PRESETS.stream().anyMatch(preset -> preset.name.equalsIgnoreCase(name));
	}

	public enum Status {
		NONE,
		ACTIVE,
		MODIFIED
	}

	public static final class Preset {
		private String name;
		private final String file;
		private JsonObject data;
		private long savedAt;

		private Preset(String name, String file, JsonObject data, long savedAt) {
			this.name = name;
			this.file = file;
			this.data = data;
			this.savedAt = savedAt;
		}

		public String name() {
			return this.name;
		}

		public long savedAt() {
			return this.savedAt;
		}

		public int modulesOn() {
			JsonObject modules = this.data.getAsJsonObject("modules");
			if (modules == null) {
				return 0;
			}
			int on = 0;
			for (var entry : modules.entrySet()) {
				JsonElement enabled = entry.getValue().isJsonObject() ? entry.getValue().getAsJsonObject().get("enabled") : null;
				if (enabled != null && enabled.isJsonPrimitive() && enabled.getAsBoolean()) {
					on++;
				}
			}
			return on;
		}
	}
}
