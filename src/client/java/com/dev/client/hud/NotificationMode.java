package com.dev.client.hud;

public enum NotificationMode {
	IN_CHAT("In Chat"),
	POPUP("Popup"),
	OFF("Off");

	private final String label;

	NotificationMode(String label) {
		this.label = label;
	}

	@Override
	public String toString() {
		return this.label;
	}
}
