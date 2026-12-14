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

public final class WorldBorders {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "world_borders.json";
	private static final String VERSION = "version";
	private static final int CURRENT_VERSION = 2;

	private static JsonObject cache;

	private WorldBorders() {
	}

	public static Border get(String server, String dimension) {
		if (VERSION.equals(server)) {
			return null;
		}
		JsonElement servers = root().get(server);
		if (servers == null || !servers.isJsonObject()) {
			return null;
		}
		JsonElement border = servers.getAsJsonObject().get(dimension);
		if (border == null || !border.isJsonObject()) {
			return null;
		}
		JsonObject object = border.getAsJsonObject();
		try {
			double radius = object.get("radius").getAsDouble();
			return radius > 0 ? new Border(object.get("centerX").getAsDouble(), object.get("centerZ").getAsDouble(), radius) : null;
		} catch (RuntimeException e) {
			return null;
		}
	}

	public static boolean put(String server, String dimension, Border border) {
		if (border.equals(get(server, dimension))) {
			return false;
		}
		JsonObject root = root();
		JsonElement servers = root.get(server);
		JsonObject byDimension = servers != null && servers.isJsonObject() ? servers.getAsJsonObject() : new JsonObject();
		JsonObject object = new JsonObject();
		object.addProperty("centerX", border.centerX());
		object.addProperty("centerZ", border.centerZ());
		object.addProperty("radius", border.radius());
		byDimension.add(dimension, object);
		root.add(server, byDimension);
		Path file = FraydPaths.folder().resolve(FILE);
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(root, writer);
			}
		} catch (IOException e) {
			Frayd.LOGGER.warn("Failed to save " + FILE, e);
		}
		return true;
	}

	private static JsonObject root() {
		if (cache != null) {
			return cache;
		}
		Path file = FraydPaths.folder().resolve(FILE);
		cache = new JsonObject();
		cache.addProperty(VERSION, CURRENT_VERSION);
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				JsonElement root = JsonParser.parseReader(reader);
				if (root.isJsonObject() && root.getAsJsonObject().has(VERSION)
						&& root.getAsJsonObject().get(VERSION).getAsInt() == CURRENT_VERSION) {
					cache = root.getAsJsonObject();
				}
			} catch (Exception e) {
				Frayd.LOGGER.warn("Failed to read " + FILE, e);
			}
		}
		return cache;
	}

	public record Border(double centerX, double centerZ, double radius) {
		public boolean contains(double x, double z) {
			return Math.abs(x - this.centerX) <= this.radius && Math.abs(z - this.centerZ) <= this.radius;
		}
	}
}
