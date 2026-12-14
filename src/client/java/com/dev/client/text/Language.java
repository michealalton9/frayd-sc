package com.dev.client.text;

public enum Language {
	AMERICAN_ENGLISH("American English", null),
	STUPID_SPEAK("Stupid Speak", "stupid_speak");

	private final String label;
	private final String file;

	Language(String label, String file) {
		this.label = label;
		this.file = file;
	}

	public String file() {
		return this.file;
	}

	@Override
	public String toString() {
		return this.label;
	}
}
