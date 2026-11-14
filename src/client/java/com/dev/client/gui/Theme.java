package com.dev.client.gui;

public enum Theme {
	LATTE("Latte", 0xEFF1F5, 0xE6E9EF, 0xDCE0E8, 0xCCD0DA, 0xBCC0CC, 0xACB0BE, 0x9CA0B0, 0x6C6F85, 0x4C4F69, 0x8839EF),
	FRAPPE("Frappé", 0x303446, 0x292C3C, 0x232634, 0x414559, 0x51576D, 0x626880, 0x737994, 0xA5ADCE, 0xC6D0F5, 0xCA9EE6),
	MACCHIATO("Macchiato", 0x24273A, 0x1E2030, 0x181926, 0x363A4F, 0x494D64, 0x5B6078, 0x6E738D, 0xA5ADCB, 0xCAD3F5, 0xC6A0F6),
	MOCHA("Mocha", 0x1E1E2E, 0x181825, 0x11111B, 0x313244, 0x45475A, 0x585B70, 0x6C7086, 0xA6ADC8, 0xCDD6F4, 0xCBA6F7);

	public final String label;
	public final int base;
	public final int mantle;
	public final int crust;
	public final int surface0;
	public final int surface1;
	public final int surface2;
	public final int overlay0;
	public final int subtext0;
	public final int text;
	public final int accent;

	Theme(String label, int base, int mantle, int crust, int surface0, int surface1, int surface2,
			int overlay0, int subtext0, int text, int accent) {
		this.label = label;
		this.base = opaque(base);
		this.mantle = opaque(mantle);
		this.crust = opaque(crust);
		this.surface0 = opaque(surface0);
		this.surface1 = opaque(surface1);
		this.surface2 = opaque(surface2);
		this.overlay0 = opaque(overlay0);
		this.subtext0 = opaque(subtext0);
		this.text = opaque(text);
		this.accent = opaque(accent);
	}

	@Override
	public String toString() {
		return this.label;
	}

	public static int mix(int from, int to, float amount) {
		int result = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int a = from >>> shift & 0xFF;
			int b = to >>> shift & 0xFF;
			result |= Math.round(a + (b - a) * amount) << shift;
		}
		return result;
	}

		public static int withAlpha(int color, int alpha) {
		return (alpha << 24) | (color & 0xFFFFFF);
	}

	private static int opaque(int rgb) {
		return 0xFF000000 | rgb;
	}
}
