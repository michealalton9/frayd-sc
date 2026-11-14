package com.dev.client.module.render;

public enum PlayerColorMode {
	STATIC("Static"),
	HEALTH("Health"),
	DISTANCE("Distance"),
	TEAM("Team");

	private final String label;

	PlayerColorMode(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return this.label;
	}
}
