package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.RegistryListSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SeedMapViewer extends Module {
	static final Set<String> DENSE = Set.of("mineshaft", "mineshaft_mesa", "buried_treasure");
	static final int MIN_DETAIL = 1;
	static final int MAX_DETAIL = 5;
	static final double MIN_UI_SCALE = 0.5;
	static final double MAX_UI_SCALE = 1.5;
	static final int MAX_BORDER = 30_000_000;
	private static final List<Identifier> DEFAULTS = List.of(
			Identifier.withDefaultNamespace("ancient_city"), Identifier.withDefaultNamespace("mansion"),
			Identifier.withDefaultNamespace("village_plains"), Identifier.withDefaultNamespace("fortress"),
			StructureKind.END_CITY_SHIP, StructureKind.END_GATEWAY);

	private final RegistryListSetting<StructureKind> shown = register(new RegistryListSetting<>("Shown Structures", StructureKind.REGISTRY,
			kind -> true, defaults()));
	private final BooleanSetting showLooted = register(new BooleanSetting("Show Looted", true));
	private final BooleanSetting showBases = register(new BooleanSetting("Show Bases", true));
	private final BooleanSetting highlightBiomes = register(new BooleanSetting("Highlight Biomes", false));
	private final RegistryListSetting<MapBiome> highlighted = register(new RegistryListSetting<>("Highlighted Biomes", MapBiome.REGISTRY,
			biome -> true, Set.of()));
	private final NumberSetting detail = register(new NumberSetting("Map Detail", 3, MIN_DETAIL, MAX_DETAIL, 1, ""));
	private final NumberSetting uiScale = register(new NumberSetting("Map UI Scale", 0.8, MIN_UI_SCALE, MAX_UI_SCALE, 0.05, "x"));
	private final EnumSetting<BorderMode> borderMode = register(new EnumSetting<>("World Border", BorderMode.AUTO));
	private final NumberSetting borderRadius = register(new NumberSetting("Border Radius", 5000, 1, MAX_BORDER, 1, ""));
	private final ButtonSetting open = register(new ButtonSetting("Open Map", this::open));

	public SeedMapViewer() {
		super("SeedMap Viewer", Category.WORLD,
				"Opens a map of a seed's structures: drag to move, scroll to zoom, click a structure for its coordinates and looted status.");
		this.shown.visibleWhen(() -> false);
		this.showLooted.visibleWhen(() -> false);
		this.showBases.visibleWhen(() -> false);
		this.highlightBiomes.visibleWhen(() -> false);
		this.highlighted.visibleWhen(() -> false);
		this.detail.visibleWhen(() -> false);
		this.uiScale.visibleWhen(() -> false);
		this.borderMode.visibleWhen(() -> false);
		this.borderRadius.visibleWhen(() -> false);
	}

	private static Set<StructureKind> defaults() {
		Set<StructureKind> kinds = new HashSet<>();
		for (Identifier id : DEFAULTS) {
			kinds.add(StructureKind.of(id));
		}
		return kinds;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(this::open);
	}

	private void open() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			if (isEnabled()) {
				setEnabled(false);
			}
			return;
		}
		if (!(mc.screen instanceof SeedMapScreen)) {
			mc.setScreen(new SeedMapScreen(this, mc.screen));
		}
	}

	void closed() {
		if (isEnabled()) {
			setEnabled(false);
		}
	}

	boolean isShown(StructureKind kind) {
		return this.shown.contains(kind);
	}

	void toggleShown(StructureKind kind) {
		this.shown.toggle(kind);
	}

	void setShown(Set<StructureKind> kinds) {
		this.shown.set(Set.copyOf(kinds));
	}

	Set<StructureKind> shown() {
		return this.shown.get();
	}

	boolean showLooted() {
		return this.showLooted.get();
	}

	void setShowLooted(boolean value) {
		this.showLooted.set(value);
	}

	boolean showBases() {
		return this.showBases.get();
	}

	void setShowBases(boolean value) {
		this.showBases.set(value);
	}

	int detail() {
		return this.detail.get().intValue();
	}

	void setDetail(int value) {
		this.detail.set((double) Math.max(MIN_DETAIL, Math.min(MAX_DETAIL, value)));
	}

	float uiScale() {
		return this.uiScale.get().floatValue();
	}

	void setUiScale(double value) {
		this.uiScale.set(Math.max(MIN_UI_SCALE, Math.min(MAX_UI_SCALE, Math.round(value * 20.0) / 20.0)));
	}

	BorderMode borderMode() {
		return this.borderMode.get();
	}

	void setBorderMode(BorderMode mode) {
		this.borderMode.set(mode);
	}

	int borderRadius() {
		return this.borderRadius.get().intValue();
	}

	void setBorderRadius(int radius) {
		this.borderRadius.set((double) Math.max(1, Math.min(MAX_BORDER, radius)));
	}

	boolean highlightBiomes() {
		return this.highlightBiomes.get();
	}

	void setHighlightBiomes(boolean value) {
		this.highlightBiomes.set(value);
	}

	Set<MapBiome> highlighted() {
		return this.highlighted.get();
	}

	boolean isHighlighted(MapBiome biome) {
		return this.highlighted.contains(biome);
	}

	void toggleHighlighted(MapBiome biome) {
		this.highlighted.toggle(biome);
	}

	void setHighlighted(Set<MapBiome> biomes) {
		this.highlighted.set(Set.copyOf(biomes));
	}

	enum BorderMode {
		OFF("Off"),
		AUTO("Auto"),
		CUSTOM("Custom");

		private final String label;

		BorderMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
