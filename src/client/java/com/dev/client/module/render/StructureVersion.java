package com.dev.client.module.render;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public enum StructureVersion {
	AUTO("Auto", 0),
	V1_21("1.21+", 21),
	V1_20("1.20", 20),
	V1_19("1.19", 19),
	V1_18("1.18", 18);

	private static final Pattern VERSION = Pattern.compile("(?<![\\d.])1\\.(\\d{1,2})(?:\\.\\d{1,2})?(?![\\d.])");
	private static final Pattern RANGE = Pattern.compile("1\\.\\d{1,2}(?:\\.\\d{1,2})?(?:\\.x)?\\s*[-–]\\s*1\\.\\d");

	private final String label;
	private final int minor;

	StructureVersion(String label, int minor) {
		this.label = label;
		this.minor = minor;
	}

	public int minor() {
		return this.minor;
	}

	boolean hides(StructureKind kind) {
		String path = kind.id().getPath();
		return this.minor < 19 && path.equals("ancient_city")
				|| this.minor < 20 && path.equals("trail_ruins")
				|| this.minor < 21 && path.equals("trial_chambers");
	}

	Map<ResourceKey<Biome>, ResourceKey<Biome>> biomeRemap() {
		Map<ResourceKey<Biome>, ResourceKey<Biome>> remap = new HashMap<>();
		if (this.minor <= 19) {
			remap.put(Biomes.CHERRY_GROVE, Biomes.MEADOW);
		}
		if (this.minor <= 18) {
			remap.put(Biomes.MANGROVE_SWAMP, Biomes.SWAMP);
		}
		return remap;
	}

	static Detection detect(String versionText, int protocol) {
		if (versionText != null && !RANGE.matcher(versionText).find()) {
			int highest = -1;
			Matcher matcher = VERSION.matcher(versionText);
			while (matcher.find()) {
				highest = Math.max(highest, Integer.parseInt(matcher.group(1)));
			}
			if (highest >= 0) {
				return new Detection(forMinor(highest), "1." + highest);
			}
		}
		if (protocol >= 767) {
			return new Detection(V1_21, "protocol " + protocol);
		}
		if (protocol >= 763) {
			return new Detection(V1_20, "protocol " + protocol);
		}
		if (protocol >= 759) {
			return new Detection(V1_19, "protocol " + protocol);
		}
		if (protocol >= 757) {
			return new Detection(V1_18, "protocol " + protocol);
		}
		if (protocol > 0) {
			return new Detection(null, "protocol " + protocol);
		}
		return null;
	}

	private static StructureVersion forMinor(int minor) {
		if (minor >= 21) {
			return V1_21;
		}
		return switch (minor) {
			case 20 -> V1_20;
			case 19 -> V1_19;
			case 18 -> V1_18;
			default -> null;
		};
	}

	@Override
	public String toString() {
		return this.label;
	}

	record Detection(StructureVersion version, String source) {
	}
}
