package com.dev.client.hook;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.ScriptSkyShade;

public final class SkyHooks {
	private SkyHooks() {
	}

	public static boolean skyDisc() {
		return ModuleManager.get(ScriptSkyShade.class).drawSky();
	}

	public static boolean hideSkyPart() {
		return ModuleManager.get(ScriptSkyShade.class).replacesSky();
	}
}
