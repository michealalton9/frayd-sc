package com.dev.client.gui.component;

import net.minecraft.client.input.CharacterEvent;

public final class TextFocus {
	private static Target focused;
	private static boolean claimed;

	private TextFocus() {
	}

	public interface Target {
		void type(String text);

		void key(int key, int modifiers);

		void blur();
	}

	static void focus(Target target) {
		claimed = true;
		if (focused != target) {
			clear();
			focused = target;
		}
	}

	static boolean has(Target target) {
		return focused == target;
	}

	public static boolean isActive() {
		return focused != null;
	}

	public static void beginClick() {
		claimed = false;
	}

	public static void endClick() {
		if (!claimed) {
			clear();
		}
	}

	public static void clear() {
		Target previous = focused;
		focused = null;
		if (previous != null) {
			previous.blur();
		}
	}

	public static boolean handleChar(CharacterEvent event) {
		if (focused == null) {
			return false;
		}
		if (event.isAllowedChatCharacter()) {
			focused.type(event.codepointAsString());
		}
		return true;
	}

	public static boolean handleKey(int key, int modifiers) {
		if (focused == null) {
			return false;
		}
		focused.key(key, modifiers);
		return true;
	}
}
