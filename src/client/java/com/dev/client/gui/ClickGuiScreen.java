package com.dev.client.gui;

import com.dev.client.module.other.BlurBackground;
import com.dev.client.FraydClient;
import com.dev.client.config.FraydConfig;
import com.dev.client.config.Presets.Preset;
import com.dev.client.config.Presets;
import com.dev.client.gui.component.ButtonElement;
import com.dev.client.gui.component.DescriptionElement;
import com.dev.client.gui.component.ExordiumNotice;
import com.dev.client.gui.component.GuiElement;
import com.dev.client.gui.component.HintElement;
import com.dev.client.gui.component.KeybindElement;
import com.dev.client.gui.component.ModuleElement;
import com.dev.client.gui.component.NumberElement;
import com.dev.client.gui.component.PresetElement;
import com.dev.client.gui.component.PresetNameElement;
import com.dev.client.gui.component.SettingElement;
import com.dev.client.gui.component.SettingRow;
import com.dev.client.gui.component.TextFocus;
import com.dev.client.gui.component.TopBar.Tab;
import com.dev.client.gui.component.TopBar;
import com.dev.client.hud.HudEditorScreen;
import com.dev.client.hud.HudSettings;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.EspLook;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.setting.Setting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ClickGuiScreen extends Screen {
	private static final int LAYOUT_VERSION = 2;
	private static final int COLUMN_WIDTH = 112;
	private static final int SETTINGS_WIDTH = 210;
	private static final int LOOK_WIDTH = 190;
	private static final int CLIENT_WIDTH = 210;
	private static final int PRESETS_WIDTH = 200;
	private static final int PRESETS_MAX_VIEW = 240;
	private static final int MARGIN = 12;
	private static final int GAP = 5;
	private static final int FOOTER = 3;
	private static final float MIN_SCALE = 0.4F;
	private static final float SETTING_TEXT_SCALE = 0.85F;
	private static final float TOOLTIP_SCALE = 0.8F;
	private static final int TOOLTIP_WIDTH = 160;
	private static final long TOOLTIP_DELAY_MILLIS = 750;
	private static final int OFF_SCREEN = -100_000;
	private static final String SETTINGS_ID = "settings";
	private static final String HUD_ID = "clickgui_hud";
	private static final String CLIENT_ID = "clickgui_client";
	private static final String PRESETS_ID = "presets";
	private static final String KEYBINDS_ID = "keybinds";

	private static final TopBar TOP_BAR = new TopBar();
	private static final Map<Category, Panel> COLUMNS = new EnumMap<>(Category.class);
	private static final List<Panel> MODULE_VIEW = new ArrayList<>();
	private static final List<Panel> SETTINGS_VIEW = new ArrayList<>();
	private static final List<GuiElement> SETTINGS_ROWS = new ArrayList<>();
	private static final List<GuiElement> LOOK_ROWS = new ArrayList<>();
	private static final List<GuiElement> KEYBIND_ROWS = new ArrayList<>();
	private static final List<GuiElement> PRESET_ROWS = new ArrayList<>();
	private static final Map<Preset, PresetElement> PRESET_ELEMENTS = new IdentityHashMap<>();
	private static final PresetNameElement PRESET_NAME = new PresetNameElement();
	private static Panel settingsPanel;
	private static Panel lookPanel;
	private static Panel keybindsPanel;
	private static List<Module> keybindModules = List.of();
	private static String lookTitle = "";
	private static EspLook shownLook;
	private static EspLook pendingLook;
	private static String pendingLookTitle;
	private static Panel hudPanel;
	private static Panel clientPanel;
	private static Panel presetsPanel;
	private static Module settingsModule;
	private static boolean centerSettings;
	private static String settingsQuery = "";
	private static int presetsVersion = -1;
	private static JsonObject savedLayout;
	private static boolean built;
	private static float layoutScale;

	private float scale = 1.0F;
	private int lastMouseX = OFF_SCREEN;
	private int lastMouseY = OFF_SCREEN;
	private long stillSince;
	private Module tooltipModule;
	private TopBar.Tab shownTab;

	public ClickGuiScreen() {
		super(Component.literal("Frayd"));
	}

	@Override
	protected void init() {
		this.scale = fitScale();
		if (!built) {
			build();
			built = true;
			if (savedLayout != null) {
				restoreLayout(savedLayout);
				savedLayout = null;
			}
		}
		rescaleLayout();
		placeDefaults();
	}

	private void rescaleLayout() {
		if (layoutScale > 0 && layoutScale != this.scale) {
			float ratio = this.scale / layoutScale;
			int oldTop = TOP_BAR.bottom(layoutScale) + GAP;
			int newTop = TOP_BAR.bottom(this.scale) + GAP;
			for (Panel panel : allPanels().values()) {
				if (panel.isPlaced()) {
					place(panel, MARGIN + Math.round((panel.x() - MARGIN) * ratio), newTop + Math.round((panel.y() - oldTop) * ratio));
				}
			}
		}
		layoutScale = this.scale;
	}

	private static void build() {
		for (Category category : Category.values()) {
			List<ModuleElement> rows = ModuleManager.byCategory(category).stream()
					.map(module -> new ModuleElement(module, ClickGuiScreen::openSettings, module1 -> module1 == settingsModule, TOP_BAR::query))
					.toList();
			Panel column = new Panel(() -> Lang.get(category.toString()), COLUMN_WIDTH, Panel.Style.COLUMN, rows).subtitle(() -> count(category));
			COLUMNS.put(category, column);
			MODULE_VIEW.add(column);
		}
		lookPanel = new Panel(() -> lookTitle, LOOK_WIDTH, Panel.Style.WINDOW, LOOK_ROWS)
				.closeAction(ClickGuiScreen::closeLook).collapsible(false).accentText();
		settingsPanel = new Panel(() -> settingsModule == null ? "" : settingsModule.displayName(), SETTINGS_WIDTH, Panel.Style.WINDOW, SETTINGS_ROWS)
				.backAction(ClickGuiScreen::closeSettings).collapsible(false).accentText();
		hudPanel = new Panel(() -> Lang.get("HUD"), CLIENT_WIDTH, Panel.Style.WINDOW, hudRows()).collapsible(false).accentText();
		clientPanel = new Panel(() -> Lang.get("Client"), CLIENT_WIDTH, Panel.Style.WINDOW, clientRows()).collapsible(false).accentText();
		syncKeybinds();
		keybindsPanel = new Panel(() -> Lang.get("Keybinds"), CLIENT_WIDTH, Panel.Style.WINDOW, KEYBIND_ROWS).collapsible(false).accentText();
		syncPresets();
		presetsPanel = new Panel(() -> Lang.get("Presets"), PRESETS_WIDTH, Panel.Style.WINDOW, PRESET_ROWS).collapsible(false).accentText().maxViewHeight(PRESETS_MAX_VIEW);
	}

	private static String count(Category category) {
		List<Module> modules = ModuleManager.byCategory(category).stream().filter(module -> !ModuleManager.isHidden(module)).toList();
		return modules.stream().filter(Module::isEnabled).count() + "/" + modules.size();
	}

	private static List<GuiElement> hudRows() {
		List<GuiElement> rows = new ArrayList<>();
		addSection(rows, "Show", HudSettings.MODULE_HUD, HudSettings.FPS_HUD, HudSettings.TPS_HUD, HudSettings.PING_HUD,
				HudSettings.SPEED_HUD, HudSettings.CURRENT_COORDS_HUD, HudSettings.NETHER_COORDS_HUD, HudSettings.LOOK_DIRECTION_HUD,
				HudSettings.SPECTATOR_LIST_HUD, HudSettings.POTION_HUD, HudSettings.ARMOR_HUD);
		addSection(rows, "Appearance", HudSettings.HUD_SCALE, HudSettings.CUSTOM_HUD_FONT, HudSettings.HUD_FONT, HudSettings.HUD_FONT_THICKNESS,
				HudSettings.STACK_SORT, HudSettings.HUD_COLOR);
		rows.add(new ButtonElement("Edit HUD Placement", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(new ClickGuiScreen()))));
		return rows;
	}

	private static List<GuiElement> clientRows() {
		List<GuiElement> rows = new ArrayList<>();
		addSection(rows, "Interface", HudSettings.CLIENT_UI_SCALE, HudSettings.BACKGROUND_TRANSPARENCY, HudSettings.NOTIFICATIONS, HudSettings.LANGUAGE);
		addSection(rows, "Privacy", HudSettings.HIDE_COORDINATES);
		addSection(rows, "Font", HudSettings.CUSTOM_FONT, HudSettings.FONT, HudSettings.FONT_THICKNESS);
		addSection(rows, "Look", HudSettings.UI_STYLE, HudSettings.THEME, HudSettings.CUSTOM_THEME_COLOR);
		addSection(rows, "Custom Colors", HudSettings.ACCENT_COLOR, HudSettings.ENABLED_COLOR, HudSettings.DISABLED_COLOR,
				HudSettings.MODULE_BACKGROUND, HudSettings.BUTTON_COLOR);
		rows.add(new ButtonElement("Reset Colors to Style", HudSettings::resetColors));
		addSection(rows, "Search", HudSettings.WOLFRAM_KEY);
		return rows;
	}

	private static void addSection(List<GuiElement> rows, String title, Setting<?>... settings) {
		rows.add(SettingElement.of(new HeaderSetting(title)).withTextScale(SETTING_TEXT_SCALE));
		for (Setting<?> setting : settings) {
			rows.add(new SettingRow(setting, SETTING_TEXT_SCALE));
		}
	}

	private static void openSettings(Module module) {
		if (module == settingsModule) {
			closeSettings();
			return;
		}
		closeLook();
		settingsModule = module;
		SETTINGS_ROWS.clear();
		SETTINGS_ROWS.add(new DescriptionElement(module.displayDescription(), SETTINGS_WIDTH - 2));
		List<Setting<?>> settings = module.getSettings();
		if (settings.size() < 2 || !(settings.get(1) instanceof HeaderSetting)) {
			SETTINGS_ROWS.add(SettingElement.of(new HeaderSetting("General")).withTextScale(SETTING_TEXT_SCALE));
		}
		for (Setting<?> setting : settings) {
			SETTINGS_ROWS.add(setting instanceof HeaderSetting || setting instanceof ButtonSetting
					? SettingElement.of(setting).withTextScale(SETTING_TEXT_SCALE)
					: new SettingRow(setting, SETTING_TEXT_SCALE));
		}
		SETTINGS_VIEW.clear();
		SETTINGS_VIEW.add(settingsPanel);
		centerSettings = true;
		settingsQuery = TOP_BAR.query();
	}

	public static boolean back() {
		if (settingsModule == null || TOP_BAR.tab() != Tab.MODULES) {
			return false;
		}
		closeSettings();
		return true;
	}

	public static void openLook(String title, EspLook look) {
		if (look == shownLook) {
			closeLook();
			return;
		}
		pendingLook = look;
		pendingLookTitle = title;
	}

	public static void closeLook(EspLook look) {
		if (look == shownLook) {
			closeLook();
		}
	}

	private static void closeLook() {
		shownLook = null;
		pendingLook = null;
		lookPanel.mouseReleased();
		SETTINGS_VIEW.remove(lookPanel);
		LOOK_ROWS.clear();
	}

	private void showPendingLook() {
		if (pendingLook == null) {
			return;
		}
		shownLook = pendingLook;
		lookTitle = pendingLookTitle;
		pendingLook = null;
		LOOK_ROWS.clear();
		for (Setting<?> setting : shownLook.settings()) {
			LOOK_ROWS.add(setting instanceof HeaderSetting
					? SettingElement.of(setting).withTextScale(SETTING_TEXT_SCALE)
					: new SettingRow(setting, SETTING_TEXT_SCALE));
		}
		int x = settingsPanel.x();
		int y = settingsPanel.y() + settingsPanel.screenHeight(this.scale) + GAP;
		if (y + scaled(Panel.HEADER_HEIGHT * 4) > this.height) {
			x = settingsPanel.x() - scaled(LOOK_WIDTH) - GAP;
			y = settingsPanel.y();
		}
		place(lookPanel, x, y);
		SETTINGS_VIEW.remove(lookPanel);
		SETTINGS_VIEW.add(lookPanel);
	}

	private static void closeSettings() {
		closeLook();
		settingsModule = null;
		settingsPanel.mouseReleased();
		SETTINGS_VIEW.clear();
		SETTINGS_ROWS.clear();
	}

	private static void syncKeybinds() {
		List<Module> bound = ModuleManager.all().stream()
				.filter(module -> module.getKeybind().get() != KeybindSetting.NONE && !ModuleManager.isHidden(module))
				.sorted(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER))
				.toList();
		if (bound.equals(keybindModules) && !KEYBIND_ROWS.isEmpty()) {
			return;
		}
		keybindModules = bound;
		KEYBIND_ROWS.clear();
		if (bound.isEmpty()) {
			KEYBIND_ROWS.add(new HintElement("No keybinds yet. Set one in a module's settings."));
		}
		for (Module module : bound) {
			KEYBIND_ROWS.add(SettingElement.of(module.getKeybind()).withLabel(module.displayName()).withTextScale(SETTING_TEXT_SCALE));
		}
	}

	private static void syncPresets() {
		if (presetsVersion == Presets.version()) {
			return;
		}
		presetsVersion = Presets.version();
		List<Preset> presets = Presets.all();
		PRESET_ELEMENTS.keySet().retainAll(presets);
		PRESET_ROWS.clear();
		PRESET_ROWS.add(PRESET_NAME);
		if (presets.isEmpty()) {
			PRESET_ROWS.add(new HintElement("No presets yet. Name one above and save."));
		}
		for (Preset preset : presets) {
			PRESET_ROWS.add(PRESET_ELEMENTS.computeIfAbsent(preset, PresetElement::new));
		}
	}

	private List<Panel> view() {
		return switch (TOP_BAR.tab()) {
			case MODULES -> settingsModule != null ? SETTINGS_VIEW : MODULE_VIEW;
			case CLICKGUI -> List.of(hudPanel, clientPanel);
			case PRESETS -> List.of(presetsPanel);
			case KEYBINDS -> List.of(keybindsPanel);
		};
	}

	private void placeDefaults() {
		int top = TOP_BAR.bottom(this.scale) + GAP;
		int index = 0;
		for (Panel column : COLUMNS.values()) {
			if (!column.isPlaced()) {
				place(column, MARGIN + index * (scaled(COLUMN_WIDTH) + GAP), top);
			}
			index++;
		}
		if (!settingsPanel.isPlaced()) {
			place(settingsPanel, this.width - scaled(SETTINGS_WIDTH) - MARGIN, top);
		}
		int pairWidth = hudPanel.screenWidth(this.scale) + GAP + clientPanel.screenWidth(this.scale);
		int pairX = (this.width - pairWidth) / 2;
		if (!hudPanel.isPlaced()) {
			place(hudPanel, pairX, top);
		}
		if (!clientPanel.isPlaced()) {
			place(clientPanel, pairX + hudPanel.screenWidth(this.scale) + GAP, top);
		}
		for (Panel window : List.of(presetsPanel, keybindsPanel)) {
			if (!window.isPlaced()) {
				place(window, (this.width - window.screenWidth(this.scale)) / 2, top);
			}
		}
	}

	public static JsonObject layout() {
		if (!built) {
			return savedLayout != null ? savedLayout : new JsonObject();
		}
		JsonObject panels = new JsonObject();
		allPanels().forEach((id, panel) -> {
			if (panel.isPlaced()) {
				JsonObject entry = new JsonObject();
				entry.addProperty("x", panel.x());
				entry.addProperty("y", panel.y());
				entry.addProperty("collapsed", panel.isCollapsed());
				panels.add(id, entry);
			}
		});
		JsonObject layout = new JsonObject();
		layout.addProperty("version", LAYOUT_VERSION);
		layout.addProperty("tab", TOP_BAR.tab().name());
		layout.addProperty("scale", layoutScale);
		layout.add("panels", panels);
		return layout;
	}

	public static void loadLayout(JsonObject layout) {
		savedLayout = layout;
	}

	private void restoreLayout(JsonObject layout) {
		if (!layout.has("version") || layout.get("version").getAsInt() != LAYOUT_VERSION) {
			return;
		}
		if (layout.has("scale")) {
			layoutScale = layout.get("scale").getAsFloat();
		}
		if (layout.has("tab")) {
			String saved = layout.get("tab").getAsString();
			if (saved.equals("HUD") || saved.equals("CLIENT")) {
				saved = Tab.CLICKGUI.name();
			}
			for (Tab tab : Tab.values()) {
				if (tab.name().equals(saved)) {
					TOP_BAR.setTab(tab);
				}
			}
		}
		JsonObject saved = layout.getAsJsonObject("panels");
		if (saved == null) {
			return;
		}
		boolean columnsSaved = COLUMNS.keySet().stream().allMatch(category -> saved.has(category.name()));
		allPanels().forEach((id, panel) -> {
			JsonObject entry = saved.getAsJsonObject(id);
			if (entry == null || !entry.has("x") || !entry.has("y") || !columnsSaved && COLUMNS.containsValue(panel)) {
				return;
			}
			place(panel, entry.get("x").getAsInt(), entry.get("y").getAsInt());
			panel.setCollapsed(entry.has("collapsed") && entry.get("collapsed").getAsBoolean());
		});
	}

	private static Map<String, Panel> allPanels() {
		Map<String, Panel> panels = new LinkedHashMap<>();
		COLUMNS.forEach((category, panel) -> panels.put(category.name(), panel));
		panels.put(SETTINGS_ID, settingsPanel);
		panels.put(HUD_ID, hudPanel);
		panels.put(CLIENT_ID, clientPanel);
		panels.put(PRESETS_ID, presetsPanel);
		panels.put(KEYBINDS_ID, keybindsPanel);
		return panels;
	}

	private float fitScale() {
		float chosen = HudSettings.CLIENT_UI_SCALE.get().floatValue();
		int columns = Category.values().length;
		float widthUnits = columns * COLUMN_WIDTH;
		float widthRoom = this.width - MARGIN * 2 - (columns - 1) * GAP;
		int tallest = TopBar.HEIGHT;
		for (Category category : Category.values()) {
			tallest = Math.max(tallest, TopBar.HEIGHT + Panel.HEADER_HEIGHT + ModuleManager.byCategory(category).size() * ModuleElement.HEIGHT + FOOTER);
		}
		float heightRoom = this.height - MARGIN * 2 - TopBar.TOP;
		float fit = Math.min(widthRoom / widthUnits, heightRoom / tallest);
		return Math.max(MIN_SCALE, Math.min(chosen, fit));
	}

	private int scaled(int width) {
		return Math.round(width * this.scale);
	}

	private void place(Panel panel, int x, int y) {
		panel.setPosition(Mth.clamp(x, 0, Math.max(0, this.width - panel.screenWidth(this.scale))),
				Mth.clamp(y, 0, Math.max(0, this.height - scaled(Panel.HEADER_HEIGHT))));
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
		if (settingsModule != null && !TOP_BAR.query().equals(settingsQuery)) {
			closeSettings();
		}
		if (centerSettings) {
			centerSettings = false;
			place(settingsPanel, (this.width - settingsPanel.screenWidth(this.scale)) / 2, TOP_BAR.bottom(this.scale) + GAP);
		}
		showPendingLook();
		syncKeybinds();
		if (TOP_BAR.tab() != this.shownTab) {
			this.shownTab = TOP_BAR.tab();
			if (this.shownTab == TopBar.Tab.PRESETS) {
				Presets.load();
			}
		}
		syncPresets();
		if (mouseX != this.lastMouseX || mouseY != this.lastMouseY) {
			this.lastMouseX = mouseX;
			this.lastMouseY = mouseY;
			this.stillSince = System.currentTimeMillis();
		}
		TextRenderer text = TextRenderer.gui();
		Palette palette = Palette.current();
		List<Panel> view = view();

		if (view.stream().anyMatch(Panel::isDragging)) {
			GridOverlay.render(graphics, this.width, this.height, palette);
		}
		int noticeX = mouseX;
		int noticeY = mouseY;
		if (ExordiumNotice.isShowing()) {
			mouseX = OFF_SCREEN;
			mouseY = OFF_SCREEN;
		}
		Panel top = topmost(view, mouseX, mouseY);
		ModuleElement.clearHovered();
		for (Panel panel : List.copyOf(view)) {
			boolean live = panel == top || panel.isDragging();
			panel.render(graphics, text, palette, this.scale, live ? mouseX : OFF_SCREEN, live ? mouseY : OFF_SCREEN, this.width, this.height);
		}
		TOP_BAR.render(graphics, text, palette, this.scale, this.width, mouseX, mouseY);
		renderTooltip(graphics, text, palette, mouseX, mouseY);
		ExordiumNotice.render(graphics, text, palette, this.scale, this.width, this.height, noticeX, noticeY);
	}

	private Panel topmost(List<Panel> view, int mouseX, int mouseY) {
		if (TOP_BAR.contains(mouseX, mouseY)) {
			return null;
		}
		for (int i = view.size() - 1; i >= 0; i--) {
			if (view.get(i).contains(mouseX, mouseY, this.scale)) {
				return view.get(i);
			}
		}
		return null;
	}

	private void renderTooltip(GuiGraphics graphics, TextRenderer gui, Palette palette, int mouseX, int mouseY) {
		Module module = ModuleElement.hovered();
		if (module != this.tooltipModule) {
			boolean due = module != null && System.currentTimeMillis() - this.stillSince >= TOOLTIP_DELAY_MILLIS;
			this.tooltipModule = due ? module : null;
		}
		if (this.tooltipModule == null) {
			return;
		}
		TextRenderer text = gui.scaled(TOOLTIP_SCALE * this.scale);
		int maxWidth = Math.round(TOOLTIP_WIDTH * this.scale);
		List<String> lines = DescriptionElement.wrap(text, module.displayDescription(), maxWidth);
		int lineHeight = text.lineHeight() + 1;
		int width = lines.stream().mapToInt(text::width).max().orElse(0) + 8;
		int height = lines.size() * lineHeight + 6;
		int x = Math.min(mouseX + 10, this.width - width - 2);
		int y = Math.min(mouseY + 10, this.height - height - 2);
		Draw.framedBox(graphics, x, y, width, height, palette.moduleBackground(), palette.accent());
		int lineY = y + 4;
		for (String line : lines) {
			text.draw(graphics, line, x + 4, lineY, palette.enabled(), false);
			lineY += lineHeight;
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		KeybindElement.cancelListening();
		NumberElement.clearFocus();
		this.stillSince = System.currentTimeMillis();
		TextFocus.beginClick();
		try {
			if (ExordiumNotice.isShowing()) {
				ExordiumNotice.mouseClicked(event.x(), event.y(), event.button());
				return true;
			}
			if (event.button() == 0 && TOP_BAR.tab() == Tab.MODULES && TOP_BAR.tabAt(event.x(), event.y()) == Tab.MODULES) {
				back();
			}
			if (TOP_BAR.mouseClicked(event.x(), event.y(), event.button())) {
				return true;
			}
			List<Panel> view = view();
			for (int i = view.size() - 1; i >= 0; i--) {
				Panel panel = view.get(i);
				if (panel.mouseClicked(event.x(), event.y(), event.button(), this.scale)) {
					if ((view == MODULE_VIEW || view == SETTINGS_VIEW) && view.remove(panel)) {
						view.add(panel);
					}
					return true;
				}
			}
			return super.mouseClicked(event, doubleClick);
		} finally {
			TextFocus.endClick();
		}
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		ExordiumNotice.mouseReleased();
		allPanels().values().forEach(Panel::mouseReleased);
		lookPanel.mouseReleased();
		this.scale = fitScale();
		layoutScale = this.scale;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		this.stillSince = System.currentTimeMillis();
		Panel top = ExordiumNotice.isShowing() ? null : topmost(view(), (int) mouseX, (int) mouseY);
		if (top != null) {
			top.mouseScrolled(mouseX, mouseY, scrollY, this.scale);
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		this.stillSince = System.currentTimeMillis();
		if (KeybindElement.handleKey(event.key())) {
			return true;
		}
		if (TextFocus.handleKey(event.key(), event.modifiers())) {
			return true;
		}
		if (FraydClient.isMenuKey(event)) {
			onClose();
			return true;
		}
		if (event.key() == GLFW.GLFW_KEY_ESCAPE && back()) {
			return true;
		}
		if (NumberElement.handleKey(event.key())) {
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (TextFocus.handleChar(event)) {
			return true;
		}
		return super.charTyped(event);
	}

	@Override
	public void removed() {
		KeybindElement.cancelListening();
		NumberElement.clearFocus();
		TextFocus.clear();
		allPanels().values().forEach(Panel::mouseReleased);
		lookPanel.mouseReleased();
		FraydConfig.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
