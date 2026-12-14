package com.dev.client.module.render;

public enum Cosmetic {
	REDEEMER("Redeemer", CosmeticSlot.BACK, "redeemer"),
	RADIO("Radio", CosmeticSlot.BACK, "radio"),
	BLOCKY_SCARF_B("Blocky Scarf (B)", CosmeticSlot.SHOULDERS, "blocky_scarf_b"),
	SCARF_B("Scarf (B)", CosmeticSlot.SHOULDERS, "scarf_b"),
	TRAFFIC_CONE("Traffic Cone", CosmeticSlot.HEAD, "traffic_cone"),
	GREAT_SWORD("Great Sword", CosmeticSlot.GEAR, "great_sword"),
	WINGS_OF_BLOOD("Wings of Blood", CosmeticSlot.BACK, "wings_of_blood", "Wing");

	private final String label;
	private final CosmeticSlot slot;
	private final String model;
	private final String flashPart;

	Cosmetic(String label, CosmeticSlot slot, String model) {
		this(label, slot, model, null);
	}

	Cosmetic(String label, CosmeticSlot slot, String model, String flashPart) {
		this.label = label;
		this.slot = slot;
		this.model = model;
		this.flashPart = flashPart;
	}

	public String label() {
		return this.label;
	}

	public CosmeticSlot slot() {
		return this.slot;
	}

	String model() {
		return this.model;
	}

	String flashPart() {
		return this.flashPart;
	}

	public static Cosmetic byLabel(String label) {
		for (Cosmetic cosmetic : values()) {
			if (cosmetic.label.equals(label)) {
				return cosmetic;
			}
		}
		return null;
	}
}
