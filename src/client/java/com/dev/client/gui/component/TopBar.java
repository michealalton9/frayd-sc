package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.hud.HudSettings;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public class TopBar implements TextFocus.Target {
	public static final int HEIGHT = 20;
	public static final int TOP = 6;
	private static final int PADDING = 3;
	private static final int TAB_PADDING = 8;
	private static final int GAP = 2;
	private static final int SEARCH_WIDTH = 100;
	private static final int SWITCH_WIDTH = 16;
	private static final int SWITCH_HEIGHT = 8;
	private static final float TEXT_SCALE = 0.9F;
	private static final String SHOW_STUB_LABEL = "Show Stub";
	private static final String BYPASS_LABEL = "Bypass";
	private static final String SEARCH_CHARACTERS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 -_";

	private final EditableText search = new EditableText(24, SEARCH_CHARACTERS);
	private Tab tab = Tab.MODULES;
	private int left;
	private float scale = 1.0F;
	private int[] tabX = new int[Tab.values().length];
	private int[] tabWidth = new int[Tab.values().length];
	private int searchX;
	private int stubX;
	private int bypassX;
	private int width;

	public Tab tab() {
		return this.tab;
	}

	public void setTab(Tab tab) {
		this.tab = tab;
	}

	public String query() {
		return this.search.text();
	}

	public int bottom(float scale) {
		return TOP + Math.round(HEIGHT * scale);
	}

	public boolean contains(double mouseX, double mouseY) {
		double localX = (mouseX - this.left) / this.scale;
		double localY = (mouseY - TOP) / this.scale;
		return localX >= 0 && localX < this.width && localY >= 0 && localY < HEIGHT;
	}

	public void render(GuiGraphics graphics, TextRenderer gui, Palette palette, float scale, int screenWidth, int mouseX, int mouseY) {
		TextRenderer text = gui.scaled(TEXT_SCALE);
		this.scale = scale;
		int x = PADDING;
		for (Tab each : Tab.values()) {
			this.tabX[each.ordinal()] = x;
			this.tabWidth[each.ordinal()] = text.width(Lang.get(each.label)) + TAB_PADDING * 2;
			x += this.tabWidth[each.ordinal()] + GAP;
		}
		this.searchX = x + 4;
		this.stubX = this.searchX + SEARCH_WIDTH + 8;
		this.bypassX = this.stubX + text.width(Lang.get(SHOW_STUB_LABEL)) + 4 + SWITCH_WIDTH + 8;
		this.width = this.bypassX + text.width(Lang.get(BYPASS_LABEL)) + 4 + SWITCH_WIDTH + PADDING + 4;
		this.left = Math.round((screenWidth - this.width * scale) / 2.0F);
		double localMouseX = (mouseX - this.left) / scale;
		double localMouseY = (mouseY - TOP) / scale;

		graphics.pose().pushMatrix();
		graphics.pose().translate(this.left, TOP);
		graphics.pose().scale(scale, scale);
		Draw.roundedPanel(graphics, 0, 0, this.width, HEIGHT, Theme.withAlpha(palette.moduleBackground(), Palette.backgroundAlpha(0xF0)), palette.button());

		int innerHeight = HEIGHT - PADDING * 2;
		for (Tab each : Tab.values()) {
			int tx = this.tabX[each.ordinal()];
			int tw = this.tabWidth[each.ordinal()];
			boolean selected = each == this.tab;
			boolean over = GuiElement.isOver(tx, PADDING, tw, innerHeight, localMouseX, localMouseY);
			if (selected) {
				Draw.roundedRect(graphics, tx, PADDING, tw, innerHeight, palette.accent());
			} else if (over) {
				Draw.roundedRect(graphics, tx, PADDING, tw, innerHeight, Theme.withAlpha(palette.button(), 0x90));
			}
			int color = selected ? palette.crust() : over ? palette.accent() : palette.disabled();
			text.draw(graphics, Lang.get(each.label), tx + TAB_PADDING, PADDING + (innerHeight - text.lineHeight()) / 2 + 1, color, false);
		}

		boolean typing = TextFocus.has(this);
		boolean searchOver = GuiElement.isOver(this.searchX, PADDING, SEARCH_WIDTH, innerHeight, localMouseX, localMouseY);
		Draw.roundedPanel(graphics, this.searchX, PADDING, SEARCH_WIDTH, innerHeight, palette.crust(),
				typing ? palette.accent() : searchOver ? palette.buttonHover() : palette.button());
		int textY = PADDING + (innerHeight - text.lineHeight()) / 2 + 1;
		String query = this.search.text();
		if (query.isEmpty() && !typing) {
			text.draw(graphics, Lang.get("Search modules..."), this.searchX + 5, textY, palette.overlay0(), false);
		} else {
			String shown = query;
			while (!shown.isEmpty() && text.width(shown) > SEARCH_WIDTH - 12) {
				shown = shown.substring(1);
			}
			text.draw(graphics, shown, this.searchX + 5, textY, palette.text(), false);
			if (typing && System.currentTimeMillis() / 500 % 2 == 0) {
				int caretX = this.searchX + 5 + text.width(shown) + 1;
				graphics.fill(caretX, textY - 1, caretX + 1, textY + text.lineHeight() - 1, palette.text());
			}
		}

		int stubWidth = this.bypassX - 8 - this.stubX + 2;
		drawSwitch(graphics, text, palette, Lang.get(SHOW_STUB_LABEL), HudSettings.SHOW_STUB.get(), this.stubX, textY,
				GuiElement.isOver(this.stubX - 2, PADDING, stubWidth, innerHeight, localMouseX, localMouseY));
		drawSwitch(graphics, text, palette, Lang.get(BYPASS_LABEL), HudSettings.BYPASS.get(), this.bypassX, textY,
				GuiElement.isOver(this.bypassX - 2, PADDING, this.width - this.bypassX - PADDING + 2, innerHeight, localMouseX, localMouseY));
		graphics.pose().popMatrix();
	}

	private static void drawSwitch(GuiGraphics graphics, TextRenderer text, Palette palette, String label, boolean on, int x, int textY, boolean over) {
		text.draw(graphics, label, x, textY, over ? palette.accent() : palette.disabled(), false);
		int switchX = x + text.width(label) + 4;
		float switchY = (HEIGHT - SWITCH_HEIGHT) / 2.0F;
		Draw.roundedRect(graphics, switchX, switchY, SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_HEIGHT / 2.0F,
				on ? palette.accent() : over ? palette.buttonHover() : palette.button());
		float knobX = on ? switchX + SWITCH_WIDTH - SWITCH_HEIGHT + 1 : switchX + 1;
		Draw.roundedRect(graphics, knobX, switchY + 1, SWITCH_HEIGHT - 2, SWITCH_HEIGHT - 2, (SWITCH_HEIGHT - 2) / 2.0F, palette.text());
	}

	public Tab tabAt(double mouseX, double mouseY) {
		if (!contains(mouseX, mouseY)) {
			return null;
		}
		double localX = (mouseX - this.left) / this.scale;
		double localY = (mouseY - TOP) / this.scale;
		int innerHeight = HEIGHT - PADDING * 2;
		for (Tab each : Tab.values()) {
			if (GuiElement.isOver(this.tabX[each.ordinal()], PADDING, this.tabWidth[each.ordinal()], innerHeight, localX, localY)) {
				return each;
			}
		}
		return null;
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!contains(mouseX, mouseY)) {
			return false;
		}
		double localX = (mouseX - this.left) / this.scale;
		double localY = (mouseY - TOP) / this.scale;
		if (button != 0) {
			return true;
		}
		int innerHeight = HEIGHT - PADDING * 2;
		Tab clicked = tabAt(mouseX, mouseY);
		if (clicked != null) {
			this.tab = clicked;
			return true;
		}
		if (GuiElement.isOver(this.searchX, PADDING, SEARCH_WIDTH, innerHeight, localX, localY)) {
			TextFocus.focus(this);
			this.tab = Tab.MODULES;
			return true;
		}
		if (localX >= this.bypassX - 2) {
			HudSettings.BYPASS.set(!HudSettings.BYPASS.get());
		} else if (localX >= this.stubX - 2) {
			HudSettings.SHOW_STUB.set(!HudSettings.SHOW_STUB.get());
		}
		return true;
	}

	@Override
	public void type(String text) {
		this.search.moveCaret(this.search.text().length(), false);
		this.search.insert(text);
	}

	@Override
	public void key(int key, int modifiers) {
		switch (key) {
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_ESCAPE -> TextFocus.clear();
			default -> this.search.key(key, modifiers);
		}
	}

	@Override
	public void blur() {
	}

	public enum Tab {
		MODULES("Modules"),
		CLICKGUI("ClickGui"),
		PRESETS("Presets"),
		KEYBINDS("Keybinds");

		private final String label;

		Tab(String label) {
			this.label = label;
		}
	}
}
