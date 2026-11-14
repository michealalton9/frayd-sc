package com.dev.client.hook;

import net.fabricmc.loader.api.FabricLoader;

public final class SodiumSupport {
	public static final String VERSION = "0.8.14";
	private static final String MOD_ID = "sodium";

	private SodiumSupport() {
	}

	public static boolean isInstalled() {
		return FabricLoader.getInstance().isModLoaded(MOD_ID);
	}

	public static boolean isSupported() {
		return FabricLoader.getInstance().getModContainer(MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString().startsWith(VERSION + "+"))
				.orElse(false);
	}
}
