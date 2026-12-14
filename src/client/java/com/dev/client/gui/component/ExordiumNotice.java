package com.dev.client.gui.component;

import com.dev.client.config.FraydConfig;
import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Util;

import java.util.List;

public final class ExordiumNotice {
	private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("exordium");
	private static final String TITLE = "Exordium detected";
	private static final String MAC_MESSAGE = "Hey! You have Exordium installed, this should not be too much of an issue if you do not mind that "
			+ "things like Nametags or EntityESP might not appear correctly. Please remove or disable the mod if you do not want "
			+ "these problems affecting your gameplay.";
	private static final String WINDOWS_MESSAGE = "Hey! You have Exordium installed, This should not be too much of an issue if you do not mind "
			+ "that things like Nametags or EntityESP Might not appear correctly, timely, or even at all. Please remove or disable "
			+ "the mod if you do not want these problems affecting your gameplay.";
	private static final int WIDTH = 230;
	private static final int PADDING = 8;
	private static final int BUTTON_HEIGHT = 14;
	private static final int BUTTON_GAP = 6;
	private static final float TEXT_SCALE = 0.85F;
	private static final int BACKDROP_ALPHA = 0x90;
	private static final ReleaseButton IGNORE = new ReleaseButton(true);
	private static final ReleaseButton NEVER = new ReleaseButton();
	private static boolean hidden;
	private static boolean showing;

	private ExordiumNotice() {
	}

	public static void menuOpened() {
		showing = INSTALLED && !hidden;
	}

	public static boolean isShowing() {
		return showing;
	}

	public static boolean isHidden() {
		return hidden;
	}

	public static void setHidden(boolean value) {
		hidden = value;
	}

	public static void render(GuiGraphics graphics, TextRenderer gui, Palette palette, float scale, int screenWidth, int screenHeight,
			int mouseX, int mouseY) {
		if (!showing) {
			return;
		}
		graphics.fill(0, 0, screenWidth, screenHeight, Theme.withAlpha(palette.crust(), BACKDROP_ALPHA));
		TextRenderer title = gui.scaled(scale);
		TextRenderer text = gui.scaled(TEXT_SCALE * scale);
		int width = Math.min(Math.round(WIDTH * scale), screenWidth - 8);
		int padding = Math.round(PADDING * scale);
		int buttonHeight = Math.round(BUTTON_HEIGHT * scale);
		int gap = Math.round(BUTTON_GAP * scale);
		List<String> lines = DescriptionElement.wrap(text, message(), width - padding * 2);
		int lineHeight = text.lineHeight() + 1;
		int height = padding + title.lineHeight() + padding / 2 + lines.size() * lineHeight + padding + buttonHeight + padding;
		int x = (screenWidth - width) / 2;
		int y = (screenHeight - height) / 2;
		Draw.roundedPanel(graphics, x, y, width, height, palette.moduleBackground(), palette.button());
		int lineY = y + padding;
		title.draw(graphics, Lang.get(TITLE), x + padding, lineY, palette.accent(), false);
		lineY += title.lineHeight() + padding / 2;
		for (String line : lines) {
			text.draw(graphics, line, x + padding, lineY, palette.enabled(), false);
			lineY += lineHeight;
		}
		int buttonY = y + height - padding - buttonHeight;
		int buttonWidth = (width - padding * 2 - gap) / 2;
		IGNORE.render(graphics, text, palette, Lang.get("Ignore"), palette.text(), x + padding, buttonY, buttonWidth, buttonHeight, mouseX, mouseY);
		NEVER.render(graphics, text, palette, Lang.get("Don't show again"), palette.text(), x + padding + buttonWidth + gap, buttonY,
				buttonWidth, buttonHeight, mouseX, mouseY);
	}

	public static void mouseClicked(double mouseX, double mouseY, int button) {
		if (!IGNORE.press(mouseX, mouseY, button)) {
			NEVER.press(mouseX, mouseY, button);
		}
	}

	public static void mouseReleased() {
		boolean ignore = IGNORE.release();
		boolean never = NEVER.release();
		if (!showing) {
			return;
		}
		if (never) {
			hidden = true;
			showing = false;
			FraydConfig.save();
		} else if (ignore) {
			showing = false;
		}
	}

	private static String message() {
		return Lang.get(Util.getPlatform() == Util.OS.OSX ? MAC_MESSAGE : WINDOWS_MESSAGE);
	}
}
