package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.text.TextRenderer;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class ModuleListHud extends HudComponent {
	private static final Comparator<Module> ORDER = Comparator
			.comparing((Module module) -> Character.toLowerCase(module.getName().charAt(0)))
			.thenComparingInt(module -> module.getName().length())
			.thenComparingInt(ModuleListHud::tiebreak);
	private static final Map<Module, Integer> TIEBREAKS = new HashMap<>();
	private static final Random RANDOM = new Random();

	public ModuleListHud() {
		super("module_list", HudSettings.MODULE_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		Comparator<Module> byWidth = Comparator.comparingInt((Module module) -> text.width(module.displayName()))
				.thenComparing(Module::getName, String.CASE_INSENSITIVE_ORDER);
		Comparator<Module> order = switch (HudSettings.STACK_SORT.get()) {
			case ALPHABETICAL -> ORDER;
			case LONGEST_FIRST -> byWidth.reversed();
			case SHORTEST_FIRST -> byWidth;
		};
		return ModuleManager.all().stream()
				.filter(Module::isEnabled)
				.sorted(order)
				.map(module -> new Line(module.displayName(), ""))
				.toList();
	}

	private static int tiebreak(Module module) {
		return TIEBREAKS.computeIfAbsent(module, m -> RANDOM.nextInt());
	}

	@Override
	public Placement initialPlacement() {
		return Placement.TOP_RIGHT;
	}
}
