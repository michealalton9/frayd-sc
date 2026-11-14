package com.dev.client.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public class AimRegionSetting extends Setting<List<AimRegionSetting.Point>> {
	public static final int MAX_POINTS = 2;

	public AimRegionSetting(String name) {
		super(name, List.of());
	}

	public List<Point> points() {
		return get();
	}

	public void add(Point point) {
		if (get().size() < MAX_POINTS) {
			List<Point> points = new ArrayList<>(get());
			points.add(point.clamped());
			set(List.copyOf(points));
		}
	}

	public void move(int index, Point point) {
		List<Point> points = new ArrayList<>(get());
		points.set(index, point.clamped());
		set(List.copyOf(points));
	}

	public void remove(int index) {
		List<Point> points = new ArrayList<>(get());
		points.remove(index);
		set(List.copyOf(points));
	}

	@Override
	public JsonElement toJson() {
		JsonArray array = new JsonArray();
		for (Point point : get()) {
			JsonArray pair = new JsonArray();
			pair.add(point.u());
			pair.add(point.v());
			array.add(pair);
		}
		return array;
	}

	@Override
	public void fromJson(JsonElement json) {
		if (!json.isJsonArray()) {
			return;
		}
		List<Point> points = new ArrayList<>();
		for (JsonElement element : json.getAsJsonArray()) {
			if (points.size() == MAX_POINTS || !element.isJsonArray() || element.getAsJsonArray().size() != 2) {
				continue;
			}
			JsonArray pair = element.getAsJsonArray();
			points.add(new Point(pair.get(0).getAsDouble(), pair.get(1).getAsDouble()).clamped());
		}
		set(List.copyOf(points));
	}

	public record Point(double u, double v) {
		Point clamped() {
			return new Point(Mth.clamp(this.u, -1.0, 1.0), Mth.clamp(this.v, 0.0, 1.0));
		}
	}
}
