package com.dev.client.text;

public enum FontWeight {
	LIGHT("Light", "_light"),
	REGULAR("Regular", ""),
	MEDIUM("Medium", "_medium"),
	SEMIBOLD("SemiBold", "_semibold"),
	BOLD("Bold", "_bold");

	private final String label;
	private final String suffix;

	FontWeight(String label, String suffix) {
		this.label = label;
		this.suffix = suffix;
	}

	public String suffix() {
		return this.suffix;
	}

	@Override
	public String toString() {
		return this.label;
	}
}
