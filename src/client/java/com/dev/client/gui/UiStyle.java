package com.dev.client.gui;

public enum UiStyle {
	FRAYD("Frayd", 0xF5A623, 0xFFBB51, 0xD1AC86, 0x412E1A, 0x824D0C),
	SOFT_BLUE("Soft Blue", 0x00AABE, 0x00F5D4, 0x9797B1, 0x0A0A0C, 0x0C4483),
	LEAFY("Leafy", 0x5DD85D, 0x0F8914, 0x92E55D, 0x091409, 0x23482D),
	MONO("Mono", 0xF2F2F2, 0xF2F2F2, 0xAAAAAA, 0x000000, 0x3B3B3B),
	CATPPUCCIN("Catppuccin"),
	JIMMY("Jimmy");

	private final String label;
	private final boolean themed;
	private final int accent;
	private final int enabled;
	private final int disabled;
	private final int background;
	private final int button;

	UiStyle(String label, int accent, int enabled, int disabled, int background, int button) {
		this.label = label;
		this.themed = false;
		this.accent = 0xFF000000 | accent;
		this.enabled = 0xFF000000 | enabled;
		this.disabled = 0xFF000000 | disabled;
		this.background = 0xFF000000 | background;
		this.button = 0xFF000000 | button;
	}

	UiStyle(String label) {
		this.label = label;
		this.themed = true;
		this.accent = 0;
		this.enabled = 0;
		this.disabled = 0;
		this.background = 0;
		this.button = 0;
	}

	public int accent(Theme theme) {
		return this.themed ? theme.accent : this.accent;
	}

	public int enabled(Theme theme) {
		return this.themed ? theme.accent : this.enabled;
	}

	public int disabled(Theme theme) {
		return this.themed ? theme.subtext0 : this.disabled;
	}

	public int background(Theme theme) {
		return this.themed ? theme.base : this.background;
	}

	public int button(Theme theme) {
		return this.themed ? theme.surface1 : this.button;
	}

	@Override
	public String toString() {
		return this.label;
	}
}
