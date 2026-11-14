package com.dev.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.function.DoubleFunction;

public class NumberSetting extends Setting<Double> {
	private final double min;
	private final double max;
	private final double step;
	private final String suffix;
	private DoubleFunction<String> formatter;

	public NumberSetting(String name, double defaultValue, double min, double max, double step, String suffix) {
		super(name, defaultValue);
		this.min = min;
		this.max = max;
		this.step = step;
		this.suffix = suffix;
	}

	@Override
	public void set(Double value) {
		double snapped = Math.round(value / this.step) * this.step;
		super.set(Math.clamp(snapped, this.min, this.max));
	}

	public double step() {
		return this.step;
	}

	public double fraction() {
		return (get() - this.min) / (this.max - this.min);
	}

	public void setFraction(double fraction) {
		set(this.min + Math.clamp(fraction, 0.0, 1.0) * (this.max - this.min));
	}

	public void displayAs(DoubleFunction<String> formatter) {
		this.formatter = formatter;
	}

	public String display() {
		double value = get();
		if (this.formatter != null) {
			return this.formatter.apply(value);
		}
		String number = this.step >= 1 ? String.valueOf((long) value) : String.format("%.2f", value);
		return number + this.suffix;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(get());
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
			set(json.getAsDouble());
		}
	}
}
