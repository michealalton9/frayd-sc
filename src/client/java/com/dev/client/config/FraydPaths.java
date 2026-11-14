package com.dev.client.config;

import com.dev.Frayd;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

public final class FraydPaths {
	private static Path folder = FabricLoader.getInstance().getConfigDir().resolve(Frayd.MOD_ID);
	private static Path config = FabricLoader.getInstance().getConfigDir().resolve(Frayd.MOD_ID + ".json");
	private static Path oldConfig = FabricLoader.getInstance().getConfigDir().resolve("shient.json");

	private FraydPaths() {
	}

	public static void useFolder(Path chosen) {
		folder = chosen;
		config = chosen.resolve(Frayd.MOD_ID + ".json");
		oldConfig = null;
	}

	public static Path folder() {
		return folder;
	}

	public static Path config() {
		return config;
	}

	public static Path oldConfig() {
		return oldConfig;
	}
}
