package com.dev.client.config;

import com.dev.Frayd;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class BruteSeeds {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "brute.json";

	private static int version;

	private BruteSeeds() {
	}

	public static String server(Minecraft mc) {
		ServerData server = mc.getCurrentServer();
		if (server != null) {
			return server.ip;
		}
		IntegratedServer local = mc.getSingleplayerServer();
		return local != null ? "singleplayer:" + local.getWorldData().getLevelName() : null;
	}

	public static String get(String server) {
		JsonElement seed = read().get(server);
		return seed != null && seed.isJsonPrimitive() ? seed.getAsString() : null;
	}

	public static int version() {
		return version;
	}

	public static void put(String server, String seed) {
		version++;
		JsonObject seeds = read();
		seeds.addProperty(server, seed);
		Path file = FraydPaths.folder().resolve(FILE);
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(seeds, writer);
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
