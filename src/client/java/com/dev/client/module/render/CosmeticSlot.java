package com.dev.client.module.render;

public enum CosmeticSlot {
	HEAD("Head"),
	SHOULDERS("Shoulders"),
	BACK("Back"),
	GEAR("Gear"),
	LOWER("Lower"),
	PLAYER_MODEL("Player Model");

	private final String label;

	CosmeticSlot(String label) {
		this.label = label;
	}

	public String label() {
		return this.label;
	}
}
