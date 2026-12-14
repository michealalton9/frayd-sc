package com.dev.client.module;

public enum Category {
	COMBAT("Combat"),
	MOVEMENT("Movement"),
	PLAYER("Player"),
	RENDER("Render"),
	WORLD("World"),
	CLIENT("Client");

	private final String label;

	Category(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return this.label;
	}
}
