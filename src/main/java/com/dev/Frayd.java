package com.dev;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class Frayd implements ModInitializer {
	public static final String MOD_ID = "frayd";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final String BANNER = "/assets/frayd/banner.txt";

	@Override
	public void onInitialize() {
		try (InputStream stream = Frayd.class.getResourceAsStream(BANNER)) {
			if (stream != null) {
				LOGGER.info("\n" + new String(stream.readAllBytes(), StandardCharsets.UTF_8).stripTrailing());
			}
		} catch (IOException ignored) {
		}
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
