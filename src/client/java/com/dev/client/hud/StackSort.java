package com.dev.client.hud;

public enum StackSort {
	ALPHABETICAL("Alphabetical"),
	LONGEST_FIRST("Longest First"),
	SHORTEST_FIRST("Shortest First");

	private final String label;

	StackSort(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return this.label;
	}
}
