package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class EspLook {
	private final BooleanSetting tracer = new BooleanSetting("Show Tracer", false);
	private final ColorSetting tracerColor;
	private final NumberSetting tracerThickness = new NumberSetting("Tracer Thickness", 1.5, 0.5, 5, 0.5, "");
	private final NumberSetting tracerTransparency = new NumberSetting("Tracer Transparency", 100, 0, 100, 5, "%");
	private final BooleanSetting outline = new BooleanSetting("Show Outline", true);
	private final ColorSetting lineColor;
	private final NumberSetting lineTransparency = new NumberSetting("Line Transparency", 100, 0, 100, 5, "%");
	private final NumberSetting lineWidth = new NumberSetting("Line Width", 2, 0.5, 5, 0.5, "");
	private final BooleanSetting fill = new BooleanSetting("Show Fill", true);
	private final ColorSetting fillColor;
	private final NumberSetting fillTransparency = new NumberSetting("Fill Transparency", 25, 0, 100, 5, "%");
	private final NumberSetting searchRadius = new NumberSetting("Search Radius", 32, 1, 32, 1, " chunks");
	private final BooleanSetting antiCrash = new BooleanSetting("Anti-Crash", true);
	private final BooleanSetting healthTag = new BooleanSetting("Health Tag", false);
	private final NumberSetting healthScale = new NumberSetting("Health Scale", 1, 0.25, 3, 0.05, "x");
	private final BooleanSetting throughWalls = new BooleanSetting("Through Walls", true);
	private final BooleanSetting showInvisible = new BooleanSetting("Show Invisible", false);
	private final List<Setting<?>> settings;

	public EspLook(int color, boolean blocks) {
		this(color, blocks ? Kind.BLOCKS : Kind.ENTITIES);
	}

	public static EspLook plain(int color) {
		return new EspLook(color, Kind.PLAIN);
	}

	private EspLook(int color, Kind kind) {
		this.tracerColor = new ColorSetting("Tracer Color", color | 0xFF000000).opaque();
		this.lineColor = new ColorSetting("Line Color", color | 0xFF000000).opaque();
		this.fillColor = new ColorSetting("Fill Color", color | 0xFF000000).opaque();
		this.tracerThickness.visibleWhen(this.tracer::get);
		this.tracerColor.visibleWhen(this.tracer::get);
		this.tracerTransparency.visibleWhen(this.tracer::get);
		this.lineColor.visibleWhen(this.outline::get);
		this.lineTransparency.visibleWhen(this.outline::get);
		this.lineWidth.visibleWhen(this.outline::get);
		this.fillColor.visibleWhen(this.fill::get);
		this.fillTransparency.visibleWhen(this.fill::get);
		this.healthScale.visibleWhen(this.healthTag::get);
		this.searchRadius.displayAs(value -> value >= 32 ? "Render distance" : (int) value + " chunks");
		List<Setting<?>> settings = new ArrayList<>(List.of(new HeaderSetting("Tracer"), this.tracer, this.tracerColor, this.tracerThickness,
				this.tracerTransparency, new HeaderSetting("Outline"), this.outline, this.lineColor, this.lineTransparency, this.lineWidth,
				new HeaderSetting("Fill"), this.fill, this.fillColor, this.fillTransparency));
		if (kind == Kind.BLOCKS) {
			settings.addAll(List.of(new HeaderSetting("Search"), this.searchRadius, this.antiCrash));
		} else if (kind == Kind.ENTITIES) {
			settings.addAll(List.of(new HeaderSetting("Health"), this.healthTag, this.healthScale,
					new HeaderSetting("Visibility"), this.throughWalls, this.showInvisible));
		}
		settings.forEach(setting -> setting.setOwner("ESP Look"));
		this.settings = List.copyOf(settings);
	}

	public List<Setting<?>> settings() {
		return this.settings;
	}

	public boolean tracer() {
		return this.tracer.get();
	}

	public int tracerColor() {
		return withTransparency(this.tracerColor.get(), this.tracerTransparency.get());
	}

	public float tracerWidth() {
		return this.tracerThickness.get().floatValue();
	}

	public int searchRadius() {
		return this.searchRadius.get().intValue();
	}

	public boolean antiCrash() {
		return this.antiCrash.get();
	}

	public boolean healthTag() {
		return this.healthTag.get();
	}

	public float healthScale() {
		return this.healthScale.get().floatValue();
	}

	public boolean throughWalls() {
		return this.throughWalls.get();
	}

	public boolean showInvisible() {
		return this.showInvisible.get();
	}

	public boolean outline() {
		return this.outline.get();
	}

	public boolean fill() {
		return this.fill.get();
	}

	public int lineColor() {
		return withTransparency(this.lineColor.get(), this.lineTransparency.get());
	}

	public float lineWidth() {
		return this.lineWidth.get().floatValue();
	}

	public int fillColor() {
		return withTransparency(this.fillColor.get(), this.fillTransparency.get());
	}

	public int rgb() {
		return this.lineColor.get() & 0xFFFFFF;
	}

	public void setRgb(int rgb) {
		int color = 0xFF000000 | rgb & 0xFFFFFF;
		this.tracerColor.set(color);
		this.lineColor.set(color);
		this.fillColor.set(color);
	}

	public JsonObject toJson() {
		JsonObject json = new JsonObject();
		for (Setting<?> setting : this.settings) {
			if (setting.isSaved()) {
				json.add(setting.getName(), setting.toJson());
			}
		}
		return json;
	}

	public void fromJson(JsonObject json) {
		for (Setting<?> setting : this.settings) {
			JsonElement value = json.get(setting.getName());
			if (setting.isSaved() && value != null) {
				setting.fromJson(value);
			}
		}
	}

	private enum Kind {
		BLOCKS,
		ENTITIES,
		PLAIN
	}

	private static int withTransparency(int color, double percent) {
		int alpha = (int) Math.round(Math.clamp(percent, 0.0, 100.0) * 2.55);
		return alpha << 24 | (color & 0xFFFFFF);
	}
}
