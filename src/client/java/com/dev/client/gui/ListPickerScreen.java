package com.dev.client.gui;

import com.dev.client.module.other.BlurBackground;
import com.dev.client.config.FraydConfig;
import com.dev.client.module.render.StructureKind;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.setting.RegistryListSetting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class ListPickerScreen<T> extends Screen {
	private static final int COLUMNS = 5;
	private static final int MAX_CELL_WIDTH = 100;
	private static final int CELL_HEIGHT = 22;
	private static final int MARGIN = 10;
	private static final int PADDING = 6;
	private static final int ROW_HEIGHT = 16;
	private static final int SCROLLBAR_WIDTH = 3;
	private static final float NAME_SCALE = 0.75F;
	private static final int SIDE_WIDTH = 130;
	private static final int GAP = 6;
	private static final int SIDE_ROW_HEIGHT = 20;

	private final RegistryListSetting<T> setting;
	private final String heading;
	private final Screen parent;
	private List<Entry<T>> all = List.of();
	private List<Entry<T>> shown = List.of();
	private String query = "";
	private int scroll;
	private int sideScroll;

	private int cellWidth;
	private int panelLeft;
	private int panelRight;
	private int panelTop;
	private int panelBottom;
	private int searchTop;
	private int gridTop;
	private int gridBottom;
	private int sideLeft;
	private int sideRight;

	public ListPickerScreen(RegistryListSetting<T> setting, String heading, Screen parent) {
		super(Component.literal(heading));
		this.setting = setting;
		this.heading = heading;
		this.parent = parent;
	}

	@Override
	protected void init() {
		int gridRoom = this.width - MARGIN * 2 - GAP - SIDE_WIDTH;
		this.cellWidth = Math.min(MAX_CELL_WIDTH, (gridRoom - PADDING * 2 - SCROLLBAR_WIDTH - 2) / COLUMNS);
		int panelWidth = this.cellWidth * COLUMNS + PADDING * 2 + SCROLLBAR_WIDTH + 2;
		this.panelLeft = (this.width - panelWidth - GAP - SIDE_WIDTH) / 2;
		this.panelRight = this.panelLeft + panelWidth;
		this.sideLeft = this.panelRight + GAP;
		this.sideRight = this.sideLeft + SIDE_WIDTH;
		this.panelTop = MARGIN;
		this.panelBottom = this.height - MARGIN;
		this.searchTop = this.panelTop + PADDING + ROW_HEIGHT + 2;
		this.gridTop = this.searchTop + ROW_HEIGHT + PADDING;
		this.gridBottom = this.panelBottom - PADDING - ROW_HEIGHT;

		TextRenderer names = TextRenderer.gui().scaled(NAME_SCALE);
		int nameWidth = this.cellWidth - 24;
		List<Entry<T>> entries = new ArrayList<>();
		for (T value : this.setting.registry()) {
			if (!this.setting.allows(value)) {
				continue;
			}
			ItemStack stack = icon(value);
			String name = name(value, stack);
			String id = this.setting.registry().getKey(value).toString();
			entries.add(new Entry<>(value, stack, name, id, fit(names, name, nameWidth)));
		}
		entries.sort(Comparator.<Entry<T>, String>comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id));
		this.all = entries;
		filter();
	}

	private void filter() {
		String needle = this.query.toLowerCase(Locale.ROOT).trim();
		this.shown = needle.isEmpty() ? this.all : this.all.stream()
				.filter(entry -> entry.name().toLowerCase(Locale.ROOT).contains(needle) || entry.id().contains(needle))
				.toList();
		this.scroll = 0;
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		BlurBackground.fraydScreen(graphics);
		graphics = OverlayRenderer.gui(graphics);
		graphics.fill(0, 0, this.width, this.height, Theme.withAlpha(Palette.current().crust(), 0x70));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics = OverlayRenderer.gui(graphics);
		super.render(graphics, mouseX, mouseY, partialTick);
		TextRenderer text = TextRenderer.gui();
		Palette palette = Palette.current().withAccentText();

		Draw.fill(graphics, this.panelLeft, this.panelTop, this.panelRight, this.panelBottom, palette.moduleBackground());
		graphics.renderOutline(this.panelLeft, this.panelTop, this.panelRight - this.panelLeft, this.panelBottom - this.panelTop, palette.accent());

		int titleY = this.panelTop + PADDING;
		text.draw(graphics, this.heading, this.panelLeft + PADDING, textY(text, titleY), palette.text(), false);
		drawButton(graphics, text, palette, doneBounds(text), Lang.get("Done"), mouseX, mouseY);
		drawButton(graphics, text, palette, clearBounds(text), Lang.get("Clear"), mouseX, mouseY);

		int searchLeft = this.panelLeft + PADDING;
		int searchRight = this.panelRight - PADDING;
		Draw.roundedPanel(graphics, searchLeft, this.searchTop, searchRight - searchLeft, ROW_HEIGHT, palette.crust(), palette.accent());
		boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
		if (this.query.isEmpty()) {
			text.draw(graphics, Lang.get("Search..."), searchLeft + 5, textY(text, this.searchTop), palette.overlay0(), false);
		} else {
			text.draw(graphics, this.query + (caret ? "_" : ""), searchLeft + 5, textY(text, this.searchTop), palette.text(), false);
		}

		Entry<T> hovered = renderGrid(graphics, palette, mouseX, mouseY);
		renderPicked(graphics, text, palette, mouseX, mouseY);

		int footerY = this.gridBottom + PADDING / 2;
		String count = this.setting.get().size() + " picked";
		text.draw(graphics, count, this.panelRight - PADDING - text.width(count), textY(text, footerY), palette.accent(), false);
		if (hovered != null) {
			text.draw(graphics, hovered.name(), this.panelLeft + PADDING, textY(text, footerY), palette.text(), false);
			TextRenderer small = text.scaled(NAME_SCALE);
			small.draw(graphics, hovered.id(), this.panelLeft + PADDING + text.width(hovered.name()) + 6,
					footerY + (ROW_HEIGHT - small.lineHeight()) / 2 + 1, palette.overlay0(), false);
		} else if (this.shown.isEmpty()) {
			text.draw(graphics, Lang.get("Nothing matches"), this.panelLeft + PADDING, textY(text, footerY), palette.subtext0(), false);
		}
	}

	private Entry<T> renderGrid(GuiGraphics graphics, Palette palette, int mouseX, int mouseY) {
		TextRenderer names = TextRenderer.gui().scaled(NAME_SCALE);
		int gridLeft = this.panelLeft + PADDING;
		Entry<T> hovered = null;
		graphics.enableScissor(gridLeft, this.gridTop, this.panelRight - PADDING, this.gridBottom);
		int firstRow = this.scroll / CELL_HEIGHT;
		int lastRow = (this.scroll + this.gridBottom - this.gridTop) / CELL_HEIGHT;
		for (int row = firstRow; row <= lastRow; row++) {
			for (int column = 0; column < COLUMNS; column++) {
				int index = row * COLUMNS + column;
				if (index >= this.shown.size()) {
					break;
				}
				Entry<T> entry = this.shown.get(index);
				int x = gridLeft + column * this.cellWidth;
				int y = this.gridTop + row * CELL_HEIGHT - this.scroll;
				boolean over = mouseY >= this.gridTop && mouseY < this.gridBottom && isOver(x, y, this.cellWidth - 2, CELL_HEIGHT - 2, mouseX, mouseY);
				boolean picked = this.setting.contains(entry.value());
				int background = picked ? Theme.withAlpha(palette.accent(), 0x50) : Theme.withAlpha(palette.button(), over ? 0x90 : 0x55);
				Draw.fill(graphics, x, y, x + this.cellWidth - 2, y + CELL_HEIGHT - 2, background);
				if (picked) {
					graphics.renderOutline(x, y, this.cellWidth - 2, CELL_HEIGHT - 2, palette.accent());
				}
				graphics.renderItem(entry.stack(), x + 2, y + 2);
				names.draw(graphics, entry.shortName(), x + 21, y + (CELL_HEIGHT - 2 - names.lineHeight()) / 2 + 1,
						picked ? palette.text() : palette.subtext0(), false);
				if (over) {
					hovered = entry;
				}
			}
		}
		graphics.disableScissor();

		int content = rows() * CELL_HEIGHT;
		int view = this.gridBottom - this.gridTop;
		if (content > view) {
			int trackX = this.panelRight - PADDING + 1;
			int thumbHeight = Math.max(12, view * view / content);
			int thumbY = this.gridTop + (view - thumbHeight) * this.scroll / maxScroll();
			Draw.fill(graphics, trackX, this.gridTop, trackX + SCROLLBAR_WIDTH, this.gridBottom, Theme.withAlpha(palette.button(), 0x55));
			Draw.fill(graphics, trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + thumbHeight, palette.button());
		}
		return hovered;
	}

	private void renderPicked(GuiGraphics graphics, TextRenderer text, Palette palette, int mouseX, int mouseY) {
		Draw.fill(graphics, this.sideLeft, this.panelTop, this.sideRight, this.panelBottom, palette.moduleBackground());
		graphics.renderOutline(this.sideLeft, this.panelTop, SIDE_WIDTH, this.panelBottom - this.panelTop, palette.accent());
		List<Entry<T>> picked = picked();
		text.draw(graphics, Lang.get("Selected") + " (" + picked.size() + ")", this.sideLeft + PADDING, textY(text, this.panelTop + PADDING), palette.text(), false);

		int top = sideListTop();
		int bottom = this.panelBottom - PADDING;
		if (picked.isEmpty()) {
			TextRenderer small = text.scaled(NAME_SCALE);
			small.draw(graphics, Lang.get("Nothing picked yet"), this.sideLeft + PADDING, top + 4, palette.overlay0(), false);
			return;
		}
		this.sideScroll = Math.clamp(this.sideScroll, 0, maxSideScroll(picked.size()));
		TextRenderer names = text.scaled(NAME_SCALE);
		int left = this.sideLeft + PADDING;
		int right = this.sideRight - PADDING;
		graphics.enableScissor(left, top, right, bottom);
		for (int i = 0; i < picked.size(); i++) {
			int y = top + i * SIDE_ROW_HEIGHT - this.sideScroll;
			if (y + SIDE_ROW_HEIGHT < top || y > bottom) {
				continue;
			}
			Entry<T> entry = picked.get(i);
			boolean over = mouseY >= top && mouseY < bottom && isOver(left, y, right - left, SIDE_ROW_HEIGHT - 2, mouseX, mouseY);
			Draw.fill(graphics, left, y, right, y + SIDE_ROW_HEIGHT - 2, Theme.withAlpha(palette.button(), over ? 0x90 : 0x55));
			graphics.renderItem(entry.stack(), left + 1, y + 1);
			String name = fit(names, entry.name(), right - left - 18 - 14);
			names.draw(graphics, name, left + 20, y + (SIDE_ROW_HEIGHT - 2 - names.lineHeight()) / 2 + 1, over ? palette.text() : palette.subtext0(), false);
			Draw.cross(graphics, right - 4 - Draw.CHEVRON_SIZE, y + (SIDE_ROW_HEIGHT - 2 - Draw.CHEVRON_SIZE) / 2, over ? palette.accent() : palette.overlay0());
		}
		graphics.disableScissor();
	}

	private List<Entry<T>> picked() {
		return this.all.stream().filter(entry -> this.setting.contains(entry.value())).toList();
	}

	private int sideListTop() {
		return this.panelTop + PADDING + ROW_HEIGHT + 2;
	}

	private int maxSideScroll(int count) {
		return Math.max(0, count * SIDE_ROW_HEIGHT - (this.panelBottom - PADDING - sideListTop()));
	}

	private void drawButton(GuiGraphics graphics, TextRenderer text, Palette palette, int[] bounds, String label, int mouseX, int mouseY) {
		boolean over = isOver(bounds[0], bounds[1], bounds[2] - bounds[0], bounds[3] - bounds[1], mouseX, mouseY);
		Draw.roundedRect(graphics, bounds[0], bounds[1], bounds[2] - bounds[0], bounds[3] - bounds[1], (bounds[3] - bounds[1]) / 2.0F,
				over ? palette.buttonHover() : palette.button());
		text.draw(graphics, label, bounds[0] + (bounds[2] - bounds[0] - text.width(label)) / 2, textY(text, bounds[1]),
				over ? palette.accent() : palette.text(), false);
	}

	private int[] doneBounds(TextRenderer text) {
		int right = this.panelRight - PADDING;
		int left = right - text.width(Lang.get("Done")) - 12;
		return new int[]{left, this.panelTop + PADDING, right, this.panelTop + PADDING + ROW_HEIGHT};
	}

	private int[] clearBounds(TextRenderer text) {
		int right = doneBounds(text)[0] - 4;
		int left = right - text.width(Lang.get("Clear")) - 12;
		return new int[]{left, this.panelTop + PADDING, right, this.panelTop + PADDING + ROW_HEIGHT};
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() != 0) {
			return super.mouseClicked(event, doubleClick);
		}
		double mouseX = event.x();
		double mouseY = event.y();
		TextRenderer text = TextRenderer.gui();
		if (isOver(doneBounds(text), mouseX, mouseY)) {
			onClose();
			return true;
		}
		if (isOver(clearBounds(text), mouseX, mouseY)) {
			this.setting.clear();
			return true;
		}
		if (mouseX >= this.sideLeft + PADDING && mouseX < this.sideRight - PADDING && mouseY >= sideListTop() && mouseY < this.panelBottom - PADDING) {
			int index = (int) ((mouseY - sideListTop() + this.sideScroll) / SIDE_ROW_HEIGHT);
			List<Entry<T>> picked = picked();
			if (index < picked.size()) {
				this.setting.toggle(picked.get(index).value());
				return true;
			}
		}
		if (mouseY >= this.gridTop && mouseY < this.gridBottom) {
			int column = (int) ((mouseX - this.panelLeft - PADDING) / this.cellWidth);
			int row = (int) ((mouseY - this.gridTop + this.scroll) / CELL_HEIGHT);
			int index = row * COLUMNS + column;
			if (mouseX >= this.panelLeft + PADDING && column < COLUMNS && index < this.shown.size()) {
				this.setting.toggle(this.shown.get(index).value());
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (mouseX >= this.sideLeft) {
			this.sideScroll = Math.clamp(this.sideScroll - (int) Math.round(scrollY * SIDE_ROW_HEIGHT * 2), 0, maxSideScroll(picked().size()));
			return true;
		}
		this.scroll = Math.clamp(this.scroll - (int) Math.round(scrollY * CELL_HEIGHT * 2), 0, maxScroll());
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (event.isAllowedChatCharacter()) {
			this.query += event.codepointAsString();
			filter();
			return true;
		}
		return super.charTyped(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_BACKSPACE && !this.query.isEmpty()) {
			boolean all = (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
			this.query = all ? "" : this.query.substring(0, this.query.offsetByCodePoints(this.query.length(), -1));
			filter();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public void removed() {
		FraydConfig.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int rows() {
		return (this.shown.size() + COLUMNS - 1) / COLUMNS;
	}

	private int maxScroll() {
		return Math.max(0, rows() * CELL_HEIGHT - (this.gridBottom - this.gridTop));
	}

	private static int textY(TextRenderer text, int rowTop) {
		return rowTop + (ROW_HEIGHT - text.lineHeight()) / 2 + 1;
	}

	private static boolean isOver(int x, int y, int width, int height, double mouseX, double mouseY) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	private static boolean isOver(int[] bounds, double mouseX, double mouseY) {
		return mouseX >= bounds[0] && mouseX < bounds[2] && mouseY >= bounds[1] && mouseY < bounds[3];
	}

	private static String fit(TextRenderer text, String name, int width) {
		if (text.width(name) <= width) {
			return name;
		}
		String cut = name;
		while (!cut.isEmpty() && text.width(cut + "...") > width) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut.strip() + "...";
	}

	public static ItemStack icon(Object value) {
		return switch (value) {
			case Item item -> new ItemStack(item);
			case Block block -> new ItemStack(block.asItem());
			case EntityType<?> type -> EntityIcons.of(type);
			case StructureKind kind -> new ItemStack(kind.icon());
			default -> ItemStack.EMPTY;
		};
	}

	public static String name(Object value, ItemStack icon) {
		return switch (value) {
			case Block block -> block.getName().getString();
			case EntityType<?> type -> type.getDescription().getString();
			case StructureKind kind -> kind.name();
			default -> icon.getHoverName().getString();
		};
	}

	private record Entry<V>(V value, ItemStack stack, String name, String id, String shortName) {
	}
}
