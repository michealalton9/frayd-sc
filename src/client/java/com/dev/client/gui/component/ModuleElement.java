package com.dev.client.gui.component;

import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class ModuleElement extends GuiElement {
	private static final int DARK_TEXT = 0xFF11111B;
	private static final int LIGHT_TEXT = 0xFFFFFFFF;
	public static final int HEIGHT = 14;
	private static final int PADDING = 7;
	private static final int DOTS_HIT_WIDTH = 12;
	private static final float TEXT_SCALE = 0.9F;
	private static final float GRAY_SATURATION = 0.2F;
	private static final float REDDISH_MIN_LEVEL = 0.6F;
	private static final float REDDISH_GREEN_BLUE = 0.4F;

	private static Module hovered;

	private final Module module;
	private final Consumer<Module> openSettings;
	private final Predicate<Module> isOpen;
	private final Supplier<String> search;

	public ModuleElement(Module module, Consumer<Module> openSettings, Predicate<Module> isOpen, Supplier<String> search) {
		this.module = module;
		this.openSettings = openSettings;
		this.isOpen = isOpen;
		this.search = search;
	}

	public static Module hovered() {
		return hovered;
	}

	public static void clearHovered() {
		hovered = null;
	}

	@Override
	public boolean isVisible() {
		if (ModuleManager.isHidden(this.module)) {
			return false;
		}
		String query = this.search.get().strip().toLowerCase(Locale.ROOT);
		return query.isEmpty() || this.module.getName().toLowerCase(Locale.ROOT).contains(query)
				|| this.module.displayName().toLowerCase(Locale.ROOT).contains(query);
	}

	@Override
	public int height() {
		return HEIGHT;
	}

	private static boolean isLight(int color) {
		int red = color >> 16 & 0xFF;
		int green = color >> 8 & 0xFF;
		int blue = color & 0xFF;
		return red * 0.299 + green * 0.587 + blue * 0.114 > 150;
	}

	private static int stubText(int color) {
		int red = color >> 16 & 0xFF;
		int green = color >> 8 & 0xFF;
		int blue = color & 0xFF;
		int max = Math.max(red, Math.max(green, blue));
		int min = Math.min(red, Math.min(green, blue));
		if (max > 0 && (max - min) / (float) max >= GRAY_SATURATION) {
			return 0xFF000000 | (~color & 0xFFFFFF);
		}
		float level = Math.max(1.0F - (red * 0.299F + green * 0.587F + blue * 0.114F) / 255.0F, REDDISH_MIN_LEVEL);
		int r = Math.round(level * 255.0F);
		int gb = Math.round(level * REDDISH_GREEN_BLUE * 255.0F);
		return 0xFF000000 | r << 16 | gb << 8 | gb;
	}

	@Override
	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		boolean over = isOver(x, y, width, HEIGHT, mouseX, mouseY);
		if (over) {
			hovered = this.module;
		}
		boolean enabled = this.module.isEnabled();
		boolean open = this.isOpen.test(this.module);
		Draw.fill(graphics, x, y, x + width, y + 1, Theme.withAlpha(palette.button(), 0x50));
		int fill = palette.enabled();
		int onFill = isLight(fill) ? DARK_TEXT : LIGHT_TEXT;
		if (enabled) {
			Draw.fill(graphics, x, y + 1, x + width, y + HEIGHT, over ? Theme.mix(fill, onFill, 0.12F) : fill);
		} else if (open) {
			Draw.fill(graphics, x, y + 1, x + width, y + HEIGHT, Theme.withAlpha(palette.accent(), 0x40));
		} else if (over) {
			Draw.fill(graphics, x, y + 1, x + width, y + HEIGHT, Theme.withAlpha(palette.button(), 0x90));
		}

		TextRenderer rowText = text.scaled(TEXT_SCALE);
		int nameColor = enabled ? onFill : open || over ? palette.accent() : this.module.isStub() ? stubText(palette.disabled()) : palette.disabled();
		rowText.draw(graphics, this.module.displayName(), x + PADDING, textY(rowText, y, HEIGHT), nameColor, false);

		boolean dotsOver = isOverDots(x, y, width, mouseX, mouseY);
		int dotsColor = enabled ? Theme.withAlpha(onFill, dotsOver ? 0xFF : 0x90)
				: open ? palette.accent() : dotsOver ? palette.text() : palette.button();
		Draw.menuDots(graphics, x + width - PADDING - 1, y + (HEIGHT - 5) / 2, dotsColor);
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (!isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			return false;
		}
		if (button == 1 || (button == 0 && isOverDots(x, y, width, mouseX, mouseY))) {
			this.openSettings.accept(this.module);
		} else if (button == 0) {
			this.module.toggle();
		}
		return true;
	}

	private static boolean isOverDots(int x, int y, int width, double mouseX, double mouseY) {
		return isOver(x + width - DOTS_HIT_WIDTH, y, DOTS_HIT_WIDTH, HEIGHT, mouseX, mouseY);
	}
}
