package com.dev.client.module.render;

import com.dev.client.config.BruteSeeds;
import com.dev.client.config.WorldBorders;
import com.dev.client.config.WorldBorders.Border;
import com.dev.client.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;

public final class MapBorder {
	private static final double DEFAULT_SIZE = 5.9E7;

	private MapBorder() {
	}

	static Border vanilla(ClientLevel level) {
		WorldBorder border = level.getWorldBorder();
		double size = border.getLerpTarget();
		return size < DEFAULT_SIZE ? new Border(border.getCenterX(), border.getCenterZ(), size / 2.0) : null;
	}

	public static Border current(Minecraft mc, ResourceKey<Level> dimension) {
		SeedMapViewer map = ModuleManager.get(SeedMapViewer.class);
		return switch (map.borderMode()) {
			case OFF -> null;
			case AUTO -> auto(mc, dimension);
			case CUSTOM -> new Border(0.0, 0.0, map.borderRadius());
		};
	}

	static Border auto(Minecraft mc, ResourceKey<Level> dimension) {
		if (mc.level != null && mc.level.dimension() == dimension) {
			Border border = vanilla(mc.level);
			if (border != null) {
				String server = BruteSeeds.server(mc);
				if (server != null) {
					WorldBorders.put(server, dimension.identifier().toString(), border);
				}
				return border;
			}
		}
		String server = BruteSeeds.server(mc);
		return server == null ? null : WorldBorders.get(server, dimension.identifier().toString());
	}

}
