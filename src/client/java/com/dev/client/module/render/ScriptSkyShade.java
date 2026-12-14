package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.config.FraydPaths;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.ChoiceSetting;
import com.dev.client.setting.EnumSetting;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

public class ScriptSkyShade extends Module {
	private static final String EXTENSION = ".fsh";
	private static final String BUNDLED_FOLDER = "/assets/frayd/sky_shade/";
	private static final List<String> BUNDLED = List.of("example_sky.fsh", "end_sky.fsh");

	private final ChoiceSetting shader = register(new ChoiceSetting("Shader", ScriptSkyShade::shaderFiles, "None"));
	private final EnumSetting<Projection> projection = register(new EnumSetting<>("Projection", Projection.DOME));
	private final ButtonSetting reload = register(new ButtonSetting("Reload", () -> load(true)));
	private final ButtonSetting openFolder = register(new ButtonSetting("Open Folder", ScriptSkyShade::openFolder));

	private String loaded;
	private Projection loadedProjection;

	public ScriptSkyShade() {
		super("Script Sky Shader", Category.WORLD,
				"Replaces the sky with a Shadertoy-style .fsh from the shaders folder in your Frayd folder, wrapped all the way around the world.");
	}

	@Override
	protected void onEnable() {
		ensureFolder();
		if (this.shader.get().isEmpty()) {
			ToggleNotifications.info("Script Sky Shader: put a Shadertoy .fsh in " + folder() + " and pick it under Shader.");
		}
	}

	@Override
	protected void onDisable() {
		SkyShader.unload();
		this.loaded = null;
		this.loadedProjection = null;
	}

	public boolean isShading() {
		return isEnabled() && SkyShader.ready();
	}

	public boolean replacesSky() {
		if (!isEnabled()) {
			return false;
		}
		if (!this.shader.get().equals(this.loaded) || this.projection.get() != this.loadedProjection) {
			load(false);
		}
		return SkyShader.ready();
	}

	public boolean drawSky() {
		return replacesSky() && SkyShader.draw();
	}

	private void load(boolean announce) {
		String name = this.shader.get();
		this.loaded = name;
		this.loadedProjection = this.projection.get();
		SkyShader.unload();
		if (name.isEmpty()) {
			return;
		}
		Path file = folder().resolve(name);
		String error;
		try {
			error = SkyShader.load(Files.readString(file), this.loadedProjection == Projection.DOME);
		} catch (IOException e) {
			error = "the file couldn't be read.";
		}
		if (error != null) {
			ToggleNotifications.info("Script Sky Shader: " + name + " wasn't loaded, " + error);
		} else if (announce) {
			ToggleNotifications.info("Script Sky Shader: loaded " + name + ".");
		}
	}

	private static List<String> shaderFiles() {
		Path folder = ensureFolder();
		try (Stream<Path> files = Files.list(folder)) {
			return files.map(path -> path.getFileName().toString())
					.filter(name -> name.toLowerCase().endsWith(EXTENSION) && !name.startsWith("._"))
					.sorted(String.CASE_INSENSITIVE_ORDER)
					.toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static void openFolder() {
		Util.getPlatform().openPath(ensureFolder());
	}

	private static Path folder() {
		return FraydPaths.folder().resolve("shaders");
	}

	private static Path ensureFolder() {
		Path folder = folder();
		try {
			if (!Files.isDirectory(folder)) {
				Files.createDirectories(folder);
				for (String name : BUNDLED) {
					try (InputStream bundled = ScriptSkyShade.class.getResourceAsStream(BUNDLED_FOLDER + name)) {
						if (bundled != null) {
							Files.copy(bundled, folder.resolve(name));
						}
					}
				}
			}
		} catch (IOException e) {
			Frayd.LOGGER.warn("Couldn't create the Frayd shaders folder " + folder, e);
		}
		return folder;
	}

	public enum Projection {
		DOME("Dome"),
		PANORAMA("Panorama");

		private final String label;

		Projection(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
