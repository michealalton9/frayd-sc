package com.dev;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoaderCheck implements PreLaunchEntrypoint {
	private static final Logger LOGGER = LoggerFactory.getLogger("Frayd");
	private static final String MINIMUM = "0.19.3";
	private static final String RECOMMENDED = "0.19.5";
	private static final String BORDER = "!".repeat(110);

	@Override
	public void onPreLaunch() {
		Version loader = FabricLoader.getInstance().getModContainer("fabricloader")
				.map(mod -> mod.getMetadata().getVersion())
				.orElse(null);
		if (loader == null || !tooOld(loader)) {
			return;
		}
		String message = "HEY! YOU/THIS PERSON IS ON THE WRONG FABRIC LOADER VERSION (" + loader.getFriendlyString()
				+ "), PLEASE UPGRADE TO (" + RECOMMENDED + ") OR REMOVE Frayd Client MOD!";
		LOGGER.error(BORDER);
		LOGGER.error(BORDER);
		for (int i = 0; i < 3; i++) {
			LOGGER.error(message);
		}
		LOGGER.error(BORDER);
		LOGGER.error(BORDER);
	}

	private static boolean tooOld(Version loader) {
		try {
			return loader.compareTo(SemanticVersion.parse(MINIMUM)) < 0;
		} catch (VersionParsingException e) {
			return false;
		}
	}
}
