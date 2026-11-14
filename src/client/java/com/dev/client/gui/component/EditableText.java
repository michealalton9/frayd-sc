package com.dev.client.gui.component;

import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

final class EditableText {
	private final int maxLength;
	private final String allowed;
	private String text = "";
	private int caret;
	private int anchor;

	EditableText(int maxLength, String allowed) {
		this.maxLength = maxLength;
		this.allowed = allowed;
	}

	String text() {
		return this.text;
	}

	int caret() {
		return this.caret;
	}

	void set(String text) {
		this.text = filter(text);
		this.caret = this.text.length();
		this.anchor = this.caret;
	}

	void selectAll() {
		this.anchor = 0;
		this.caret = this.text.length();
	}

	boolean hasSelection() {
		return this.caret != this.anchor;
	}

	int selectionStart() {
		return Math.min(this.caret, this.anchor);
	}

	int selectionEnd() {
		return Math.max(this.caret, this.anchor);
	}

	void moveCaret(int index, boolean extend) {
		this.caret = Math.clamp(index, 0, this.text.length());
		if (!extend) {
			this.anchor = this.caret;
		}
	}

	boolean insert(String typed) {
		String clean = filter(typed);
		int room = this.maxLength - (this.text.length() - (selectionEnd() - selectionStart()));
		if (clean.length() > room) {
			clean = clean.substring(0, Math.max(0, room));
		}
		if (clean.isEmpty() && !hasSelection()) {
			return false;
		}
		int start = selectionStart();
		this.text = this.text.substring(0, start) + clean + this.text.substring(selectionEnd());
		this.caret = start + clean.length();
		this.anchor = this.caret;
		return true;
	}

	boolean key(int key, int modifiers) {
		boolean shortcut = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
		boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
		Minecraft mc = Minecraft.getInstance();
		switch (key) {
			case GLFW.GLFW_KEY_A -> {
				if (shortcut) {
					selectAll();
				}
				return false;
			}
			case GLFW.GLFW_KEY_C -> {
				if (shortcut) {
					mc.keyboardHandler.setClipboard(selectedOrAll());
				}
				return false;
			}
			case GLFW.GLFW_KEY_X -> {
				if (!shortcut) {
					return false;
				}
				mc.keyboardHandler.setClipboard(selectedOrAll());
				if (!hasSelection()) {
					selectAll();
				}
				return insert("");
			}
			case GLFW.GLFW_KEY_V -> {
				return shortcut && insert(mc.keyboardHandler.getClipboard());
			}
			case GLFW.GLFW_KEY_BACKSPACE -> {
				if (!hasSelection()) {
					this.anchor = shortcut ? 0 : Math.max(0, this.caret - 1);
				}
				return insert("");
			}
			case GLFW.GLFW_KEY_DELETE -> {
				if (!hasSelection()) {
					this.anchor = shortcut ? this.text.length() : Math.min(this.text.length(), this.caret + 1);
				}
				return insert("");
			}
			case GLFW.GLFW_KEY_LEFT -> {
				if (hasSelection() && !shift) {
					moveCaret(selectionStart(), false);
				} else {
					moveCaret(shortcut ? 0 : this.caret - 1, shift);
				}
				return false;
			}
			case GLFW.GLFW_KEY_RIGHT -> {
				if (hasSelection() && !shift) {
					moveCaret(selectionEnd(), false);
				} else {
					moveCaret(shortcut ? this.text.length() : this.caret + 1, shift);
				}
				return false;
			}
			case GLFW.GLFW_KEY_HOME -> {
				moveCaret(0, shift);
				return false;
			}
			case GLFW.GLFW_KEY_END -> {
				moveCaret(this.text.length(), shift);
				return false;
			}
			default -> {
				return false;
			}
		}
	}

	int indexAt(TextRenderer font, int visibleStart, double relativeX) {
		String shown = this.text.substring(Math.min(visibleStart, this.text.length()));
		for (int i = 0; i < shown.length(); i++) {
			int before = font.width(shown.substring(0, i));
			int after = font.width(shown.substring(0, i + 1));
			if (relativeX < (before + after) / 2.0) {
				return visibleStart + i;
			}
		}
		return visibleStart + shown.length();
	}

	private String selectedOrAll() {
		return hasSelection() ? this.text.substring(selectionStart(), selectionEnd()) : this.text;
	}

	private String filter(String input) {
		StringBuilder clean = new StringBuilder();
		for (char c : input.toCharArray()) {
			if (this.allowed.indexOf(c) >= 0) {
				clean.append(c);
			}
		}
		return clean.toString();
	}
}
