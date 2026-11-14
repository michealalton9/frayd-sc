package com.dev.client.text;

import com.dev.Frayd;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

import java.util.EnumMap;
import java.util.Map;

public enum FraydFont {
	COMFORTAA("Comfortaa", "comfortaa"),
	INTER("Inter", "inter"),
	POPPINS("Poppins", "poppins"),
	NUNITO("Nunito", "nunito"),
	QUICKSAND("Quicksand", "quicksand"),
	MONTSERRAT("Montserrat", "montserrat"),
	ROBOTO("Roboto", "roboto"),
	UBUNTU("Ubuntu", "ubuntu"),
	JETBRAINS_MONO("JetBrains Mono", "jetbrains_mono"),
	LEXEND("Lexend", "lexend");

	private final String label;
	private final Map<FontWeight, Style> styles = new EnumMap<>(FontWeight.class);

	FraydFont(String label, String path) {
		this.label = label;
		for (FontWeight weight : FontWeight.values()) {
			this.styles.put(weight, Style.EMPTY.withFont(new FontDescription.Resource(Frayd.id(path + weight.suffix()))));
		}
	}

	public Style style(FontWeight weight) {
		return this.styles.get(weight);
	}

	@Override
	public String toString() {
		return this.label;
	}
}
