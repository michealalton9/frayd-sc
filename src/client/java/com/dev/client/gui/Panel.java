package com.dev.client.gui;

import com.dev.client.gui.component.GuiElement;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.function.Supplier;

public class Panel {
	public static final int HEADER_HEIGHT = 16;
	private static final int FOOTER_HEIGHT = 3;
	private static final int PADDING = 7;
	private static final int BACK_WIDTH = 8;
	private static final int BOTTOM_MARGIN = 4;
	private static final int SCROLL_STEP = 20;
	private static final int SCROLLBAR_WIDTH = 2;
	private static final float SUBTITLE_SCALE = 0.75F;

	private final Supplier<String> title;
	private final int width;
	private final Style style;
	private final List<? extends GuiElement> elements;
	private Supplier<String> subtitle;
	private Runnable closeAction;
	private Runnable backAction;
	private boolean collapsible = true;
	private int maxViewHeight = Integer.MAX_VALUE;
	private boolean accentText;

	private int x;
	private int y;
	private boolean placed;
	private boolean collapsed;
	private boolean dragging;
	private int dragOffsetX;
	private int dragOffsetY;
	private int scroll;
	private int viewHeight = Integer.MAX_VALUE;

	public Panel(String title, int width, Style style, List<? extends GuiElement> elements) {
		this(() -> title, width, style, elements);
	}

	public Panel(Supplier<String> title, int width, Style style, List<? extends GuiElement> elements) {
		this.title = title;
		this.width = width;
		this.style = style;
		this.elements = elements;
	}

	public Panel subtitle(Supplier<String> subtitle) {
		this.subtitle = subtitle;
		return this;
	}

	public Panel closeAction(Runnable closeAction) {
		this.closeAction = closeAction;
		return this;
	}

	public Panel backAction(Runnable backAction) {
		this.backAction = backAction;
		return this;
	}

	public Panel collapsible(boolean collapsible) {
		this.collapsible = collapsible;
		return this;
	}

	public Panel accentText() {
		this.accentText = true;
		return this;
	}

	public Panel maxViewHeight(int maxViewHeight) {
		this.maxViewHeight = maxViewHeight;
		return this;
	}

	public int naturalHeight() {
		return HEADER_HEIGHT + contentHeight();
	}

	public void setPosition(int x, int y) {
		this.x = x;
		this.y = y;
		this.placed = true;
	}

	public boolean isPlaced() {
		return this.placed;
	}

	public int x() {
		return this.x;
	}

	public int y() {
		return this.y;
	}

	public boolean isCollapsed() {
		return this.collapsed;
	}

	public void setCollapsed(boolean collapsed) {
		this.collapsed = collapsed && this.collapsible;
	}

	public int screenWidth(float scale) {
		return Math.round(this.width * scale);
	}

	public int screenHeight(float scale) {
		return Math.round(height() * scale);
	}

	public boolean contains(double mouseX, double mouseY, float scale) {
		double localX = (mouseX - this.x) / scale;
		double localY = (mouseY - this.y) / scale;
		return localX >= 0 && localX < this.width && localY >= 0 && localY < height();
	}

	public void render(GuiGraphics graphics, TextRenderer text, Palette palette, float scale, int mouseX, int mouseY, int screenWidth, int screenHeight) {
		if (this.dragging) {
			this.x = Mth.clamp(mouseX - this.dragOffsetX, 0, Math.max(0, screenWidth - screenWidth(scale)));
			this.y = Mth.clamp(mouseY - this.dragOffsetY, 0, Math.max(0, screenHeight - Math.round(HEADER_HEIGHT * scale)));
		}
		int localMouseX = (int) Math.floor((mouseX - this.x) / scale);
		int localMouseY = (int) Math.floor((mouseY - this.y) / scale);
		this.viewHeight = Math.min(this.maxViewHeight, Math.max(0, (int) Math.floor((screenHeight - this.y) / scale) - HEADER_HEIGHT - BOTTOM_MARGIN));
		this.scroll = Mth.clamp(this.scroll, 0, maxScroll());

		graphics.pose().pushMatrix();
		graphics.pose().translate(this.x, this.y);
		graphics.pose().scale(scale, scale);

		int height = height();
		int body = this.style == Style.COLUMN
				? Theme.withAlpha(Theme.mix(palette.moduleBackground(), 0xFF000000, 0.45F), Palette.backgroundAlpha(0xE0))
				: palette.moduleBackground();
		Draw.roundedPanel(graphics, 0, 0, this.width, height, body, palette.button());
		renderHeader(graphics, text, palette, localMouseX, localMouseY);

		if (!this.collapsed && !this.elements.isEmpty()) {
			int content = contentHeight();
			graphics.enableScissor(1, HEADER_HEIGHT, this.width - 1, HEADER_HEIGHT + Math.min(content, this.viewHeight));
			int elementY = HEADER_HEIGHT - this.scroll;
			Palette elementPalette = this.accentText ? palette.withAccentText() : palette;
			for (GuiElement element : this.elements) {
				if (!element.isVisible()) {
					continue;
				}
				element.render(graphics, text, elementPalette, 1, elementY, this.width - 2, localMouseX, localMouseY);
				elementY += element.height();
			}
			graphics.disableScissor();

			if (maxScroll() > 0) {
				int thumbHeight = Math.max(10, this.viewHeight * this.viewHeight / content);
				int thumbY = HEADER_HEIGHT + (this.viewHeight - thumbHeight) * this.scroll / maxScroll();
				Draw.fill(graphics, this.width - 1 - SCROLLBAR_WIDTH, thumbY, this.width - 1, thumbY + thumbHeight, palette.button());
			}
		}

		graphics.pose().popMatrix();
	}

	private void renderHeader(GuiGraphics graphics, TextRenderer text, Palette palette, int mouseX, int mouseY) {
		boolean window = this.style == Style.WINDOW;
		if (window) {
			Draw.roundedRect(graphics, 0, 0, this.width, HEADER_HEIGHT, palette.accent());
			Draw.fill(graphics, 0, HEADER_HEIGHT - 3, this.width, HEADER_HEIGHT, palette.accent());
		} else {
			Draw.roundedTop(graphics, 1, 1, this.width - 2, HEADER_HEIGHT - 2, palette.moduleBackground());
			Draw.fill(graphics, 1, HEADER_HEIGHT - 1, this.width - 1, HEADER_HEIGHT, palette.accent());
		}
		int titleColor = window ? palette.crust() : palette.accent();

		int right = this.width - PADDING;
		int controlY = (HEADER_HEIGHT - Draw.CHEVRON_SIZE) / 2;
		boolean controlHovered = isOverControl(mouseX, mouseY);
		if (this.closeAction != null) {
			Draw.cross(graphics, right - Draw.CHEVRON_SIZE, controlY, window ? Theme.withAlpha(palette.crust(), controlHovered ? 0xFF : 0xA0)
					: controlHovered ? palette.text() : palette.overlay0());
			right -= Draw.CHEVRON_SIZE + 4;
		}
		if (this.subtitle != null) {
			TextRenderer small = text.scaled(SUBTITLE_SCALE);
			String value = this.subtitle.get();
			int subtitleX = right - small.width(value);
			small.draw(graphics, value, subtitleX, (HEADER_HEIGHT - small.lineHeight()) / 2 + 1, window ? palette.crust() : palette.disabled(), false);
			right = subtitleX - 4;
		}

		int left = PADDING;
		if (this.backAction != null) {
			boolean backHovered = isOverBack(mouseX, mouseY);
			Draw.chevronLeft(graphics, left - 1, controlY, window ? Theme.withAlpha(palette.crust(), backHovered ? 0xFF : 0xA0)
					: backHovered ? palette.text() : palette.overlay0());
			left += BACK_WIDTH;
		}
		String title = this.title.get();
		int room = right - left;
		int titleWidth = text.width(title);
		TextRenderer titleText = titleWidth > room ? text.scaled((float) room / titleWidth) : text;
		titleText.draw(graphics, title, left, (HEADER_HEIGHT - titleText.lineHeight()) / 2 + 1, titleColor, false);
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button, float scale) {
		if (!contains(mouseX, mouseY, scale)) {
			return false;
		}
		double localX = (mouseX - this.x) / scale;
		double localY = (mouseY - this.y) / scale;
		if (localY < HEADER_HEIGHT) {
			if (button == 0 && this.backAction != null && isOverBack(localX, localY)) {
				this.backAction.run();
			} else if (button == 0 && this.closeAction != null && isOverControl(localX, localY)) {
				this.closeAction.run();
			} else if (button == 0) {
				this.dragging = true;
				this.dragOffsetX = (int) mouseX - this.x;
				this.dragOffsetY = (int) mouseY - this.y;
			} else if (button == 1 && this.collapsible) {
				this.collapsed = !this.collapsed;
			}
			return true;
		}
		int elementY = HEADER_HEIGHT - this.scroll;
		for (GuiElement element : this.elements) {
			if (!element.isVisible()) {
				continue;
			}
			if (element.mouseClicked(1, elementY, this.width - 2, localX, localY, button)) {
				break;
			}
			elementY += element.height();
		}
		return true;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double amount, float scale) {
		if (this.collapsed || !contains(mouseX, mouseY, scale) || maxScroll() == 0) {
			return false;
		}
		this.scroll = Mth.clamp(this.scroll - (int) Math.round(amount * SCROLL_STEP), 0, maxScroll());
		return true;
	}

	public boolean isDragging() {
		return this.dragging;
	}

	public void mouseReleased() {
		this.dragging = false;
		this.elements.forEach(GuiElement::mouseReleased);
	}

	private boolean isOverBack(double localX, double localY) {
		return localX >= 0 && localX < PADDING + BACK_WIDTH - 2 && localY >= 0 && localY < HEADER_HEIGHT;
	}

	private boolean isOverControl(double localX, double localY) {
		int controlX = this.width - PADDING - Draw.CHEVRON_SIZE;
		return localX >= controlX - 4 && localX < this.width - 2 && localY >= 0 && localY < HEADER_HEIGHT;
	}

	private int height() {
		if (this.collapsed || this.elements.isEmpty()) {
			return HEADER_HEIGHT;
		}
		return HEADER_HEIGHT + Math.min(contentHeight(), this.viewHeight);
	}

	private int contentHeight() {
		return this.elements.stream().filter(GuiElement::isVisible).mapToInt(GuiElement::height).sum() + FOOTER_HEIGHT;
	}

	private int maxScroll() {
		return Math.max(0, contentHeight() - this.viewHeight);
	}

	public enum Style {
		COLUMN,
		WINDOW
	}
}
