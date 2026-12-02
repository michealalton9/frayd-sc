package com.dev.client.module.other;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.movement.AutoBridger;
import com.dev.client.module.render.Freecam;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class NoHack extends Module {
	private static final Set<Class<? extends Module>> NEVER_RESTORED = Set.of(AutoBridger.class, Freecam.class);
	private static NoHack instance;

	private final Set<Module> pending = new LinkedHashSet<>();

	public NoHack() {
		super("NoHack", Category.CLIENT, "Turns every module off and hides the HUD until you turn it off again, then brings back everything that was on. Stays on through restarts.");
		instance = this;
	}

	public static boolean isActive() {
		return instance != null && instance.isEnabled();
	}

	public static boolean blocks(Module module) {
		return isActive() && module != instance;
	}

	public static boolean defers(Module module, boolean enabled) {
		if (!blocks(module)) {
			return false;
		}
		if (enabled) {
			if (!NEVER_RESTORED.contains(module.getClass())) {
				instance.pending.add(module);
			}
			return true;
		}
		instance.pending.remove(module);
		return false;
	}

	public static boolean isPending(Module module) {
		return isActive() && instance.pending.contains(module);
	}

	@Override
	protected void onEnable() {
		this.pending.clear();
		List<Module> on = ModuleManager.all().stream().filter(module -> module != this && module.isEnabled()).toList();
		for (Module module : on) {
			module.setEnabled(false);
		}
		for (Module module : on) {
			if (!NEVER_RESTORED.contains(module.getClass())) {
				this.pending.add(module);
			}
		}
	}

	@Override
	protected void onDisable() {
		List<Module> restore = new ArrayList<>(this.pending);
		this.pending.clear();
		for (Module module : restore) {
			module.setEnabled(true);
		}
	}

	public static void forget() {
		if (instance != null) {
			instance.pending.clear();
		}
	}
}
