package com.dev.client.config;

import com.dev.Frayd;
import com.dev.client.gui.ClickGuiScreen;
import com.dev.client.gui.component.ExordiumNotice;
import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudManager;
import com.dev.client.hud.HudSettings;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.Setting;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class FraydConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, List<String>> OLD_NAMES = Map.ofEntries(
			Map.entry("CrystalAssist", List.of("Crystal Assist")),
			Map.entry("Bow AimAssist", List.of("BowAim Assist", "Bow Aim Assist")),
			Map.entry("BlockSelection", List.of("Block Selection")),
			Map.entry("TimeChanger", List.of("Time Changer")),
			Map.entry("StreamBypass", List.of("Stream Bypass")),
			Map.entry("AutoTotem", List.of("Auto Totem")),
			Map.entry("AimAssist", List.of("Aim Assist")),
			Map.entry("NoRender", List.of("No Render")),
			Map.entry("ItemLocator", List.of("Item Locator")),
			Map.entry("GuiMove", List.of("Inven Move")),
			Map.entry("LogoutESP", List.of("LogOutESP")));
	private static final Map<String, String> OLD_SETTING_NAMES = Map.of(
			"Background Color", "Module Background Color",
			"Extra: Attack", "Extra Attack Range",
			"Extra: Block", "Extra Block Reach",
			"Hunger", "Hunger Guard");

	private FraydConfig() {
	}

	public static void load() {
		Path path = FraydPaths.config();
		Path oldPath = FraydPaths.oldConfig();
		if (oldPath != null && !Files.exists(path) && Files.exists(oldPath)) {
			try {
				Files.move(oldPath, path);
			} catch (IOException e) {
				Frayd.LOGGER.warn("Couldn't rename the old Shient config, reading it from where it is", e);
			}
		}
		Path source = Files.exists(path) ? path : oldPath != null && Files.exists(oldPath) ? oldPath : null;
		if (source == null) {
			save();
			return;
		}
		try (Reader reader = Files.newBufferedReader(source)) {
			JsonElement root = JsonParser.parseReader(reader);
			if (root.isJsonObject()) {
				read(root.getAsJsonObject());
			}
		} catch (Exception e) {
			Frayd.LOGGER.warn("Failed to load Frayd config, using defaults", e);
		}
	}

	public static void save() {
		try {
			Path path = FraydPaths.config();
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(write(), writer);
			}
		} catch (IOException e) {
			Frayd.LOGGER.warn("Failed to save Frayd config", e);
		}
	}

	public static JsonObject snapshot() {
		JsonObject root = new JsonObject();
		root.add("modules", writeModules());
		JsonObject hud = writeHud();
		if (HudSettings.isJimmy()) {
			hud.getAsJsonObject("clientUi").add(HudSettings.UI_STYLE.getName(), new JsonPrimitive(HudSettings.lookStyle().name()));
		}
		root.add("hud", hud);
		return root;
	}

	public static void apply(JsonObject root) {
		readModules(root);
		readHud(root);
	}

	private static void read(JsonObject root) {
		readModules(root);
		JsonObject menu = root.getAsJsonObject("menu");
		if (menu != null) {
			ClickGuiScreen.loadLayout(menu);
		}
		readHud(root);
		JsonElement activePreset = root.get("activePreset");
		if (activePreset != null && activePreset.isJsonPrimitive()) {
			Presets.setActiveName(activePreset.getAsString());
		}
		JsonElement hideExordium = root.get("hideExordiumNotice");
		ExordiumNotice.setHidden(hideExordium != null && hideExordium.isJsonPrimitive() && hideExordium.getAsBoolean());
	}

	static void renameOldModules(JsonObject snapshot) {
		JsonObject modules = snapshot.getAsJsonObject("modules");
		if (modules == null) {
			return;
		}
		for (Map.Entry<String, List<String>> names : OLD_NAMES.entrySet()) {
			for (String oldName : names.getValue()) {
				JsonElement entry = modules.remove(oldName);
				if (entry != null && !modules.has(names.getKey())) {
					modules.add(names.getKey(), entry);
				}
			}
		}
	}

	private static void readModules(JsonObject root) {
		JsonObject modules = root.getAsJsonObject("modules");
		if (modules != null) {
			for (Module module : ModuleManager.all()) {
				JsonObject entry = modules.getAsJsonObject(module.getName());
				for (String oldName : OLD_NAMES.getOrDefault(module.getName(), List.of())) {
					if (entry == null) {
						entry = modules.getAsJsonObject(oldName);
					}
				}
				if (entry == null) {
					continue;
				}
				readSettings(entry.getAsJsonObject("settings"), module.getSettings());
				if (entry.has("enabled")) {
					module.setEnabled(entry.get("enabled").getAsBoolean());
				}
			}
		}
	}

	private static void readHud(JsonObject root) {
		JsonObject hud = root.getAsJsonObject("hud");
		if (hud != null) {
			readSettings(hud.getAsJsonObject("clientUi"), HudSettings.CLIENT_UI);
			HudSettings.followLook();
			readSettings(hud.getAsJsonObject("onScreen"), HudSettings.ON_SCREEN_HUD);
			JsonObject positions = hud.getAsJsonObject("positions");
			if (positions != null) {
				for (HudComponent component : HudManager.COMPONENTS) {
					JsonArray position = positions.getAsJsonArray(component.getId());
					if (position != null && position.size() == 2) {
						component.setFractions(position.get(0).getAsDouble(), position.get(1).getAsDouble());
					}
				}
			}
		}
	}

	private static void readSettings(JsonObject json, List<Setting<?>> settings) {
		if (json == null) {
			return;
		}
		for (Setting<?> setting : settings) {
			if (!setting.isSaved()) {
				continue;
			}
			JsonElement value = json.get(setting.getName());
			if (value == null && OLD_SETTING_NAMES.containsKey(setting.getName())) {
				value = json.get(OLD_SETTING_NAMES.get(setting.getName()));
			}
			if (value != null) {
				setting.fromJson(value);
			}
		}
	}

	private static JsonObject write() {
		JsonObject root = snapshot();
		root.add("menu", ClickGuiScreen.layout());
		if (Presets.activeName() != null) {
			root.addProperty("activePreset", Presets.activeName());
		}
		if (ExordiumNotice.isHidden()) {
			root.addProperty("hideExordiumNotice", true);
		}
		return root;
	}

	private static JsonObject writeModules() {
		JsonObject modules = new JsonObject();
		for (Module module : ModuleManager.all()) {
			JsonObject entry = new JsonObject();
			entry.addProperty("enabled", module.isSwitchedOn());
			if (!module.getSettings().isEmpty()) {
				entry.add("settings", writeSettings(module.getSettings()));
			}
			modules.add(module.getName(), entry);
		}
		return modules;
	}

	private static JsonObject writeHud() {
		JsonObject hud = new JsonObject();
		hud.add("clientUi", writeSettings(HudSettings.CLIENT_UI));
		hud.add("onScreen", writeSettings(HudSettings.ON_SCREEN_HUD));
		JsonObject positions = new JsonObject();
		for (HudComponent component : HudManager.COMPONENTS) {
			if (component.isPlaced()) {
				JsonArray position = new JsonArray();
				position.add(component.getFractionX());
				position.add(component.getFractionY());
				positions.add(component.getId(), position);
			}
		}
		hud.add("positions", positions);
		return hud;
	}

	private static JsonObject writeSettings(List<Setting<?>> settings) {
		JsonObject json = new JsonObject();
		for (Setting<?> setting : settings) {
			if (setting.isSaved()) {
				json.add(setting.getName(), setting.toJson());
			}
		}
		return json;
	}
}
