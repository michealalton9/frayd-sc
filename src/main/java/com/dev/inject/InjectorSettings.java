package com.dev.inject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class InjectorSettings {
	private static final String FOLDER = "folder";
	private static final String OS = System.getProperty("os.name").toLowerCase();
	private static final Path HOME = Path.of(System.getProperty("user.home"));

	private InjectorSettings() {
	}

	static Path folder() {
		String saved = load().getProperty(FOLDER);
		return saved != null ? Path.of(saved) : HOME.resolve("Documents").resolve("Frayd");
	}

	static void setFolder(Path folder) {
		Properties properties = load();
		properties.setProperty(FOLDER, folder.toString());
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			try (OutputStream out = Files.newOutputStream(file)) {
				properties.store(out, "Frayd injector");
			}
		} catch (IOException ignored) {
		}
	}

	private static Properties load() {
		Properties properties = new Properties();
		Path file = file();
		if (Files.exists(file)) {
			try (InputStream in = Files.newInputStream(file)) {
				properties.load(in);
			} catch (IOException ignored) {
			}
		}
		return properties;
	}

	private static Path file() {
		if (OS.contains("mac")) {
			return HOME.resolve("Library/Application Support/Frayd/injector.properties");
		}
		if (OS.contains("win")) {
			String appData = System.getenv("APPDATA");
			return (appData != null ? Path.of(appData) : HOME).resolve("Frayd").resolve("injector.properties");
		}
		return HOME.resolve(".config/frayd/injector.properties");
	}
}
