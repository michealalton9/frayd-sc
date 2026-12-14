package com.dev.client.hook;

import net.fabricmc.loader.api.FabricLoader;

import java.util.List;

public final class SodiumSupport {
	public static final List<String> VERSIONS = List.of("0.8.14", "0.8.15");
	private static final String MOD_ID = "sodium";

	private SodiumSupport() {
	}

	public static boolean isInstalled() {
		return FabricLoader.getInstance().isModLoaded(MOD_ID);
	}

	public static boolean isSupported() {
		return FabricLoader.getInstance().getModContainer(MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
				.map(version -> VERSIONS.stream().anyMatch(supported -> version.startsWith(supported + "+")))
				.orElse(false);
	}

	public static String versionList() {
		return String.join(" or ", VERSIONS);
	}
}
