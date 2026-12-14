package com.dev.client.module.render;

import com.dev.client.config.BruteSeeds;
import com.dev.client.config.FraydConfig;
import com.dev.client.config.LootedStructures;
import com.dev.client.config.MapBases;
import com.dev.client.config.WorldBorders.Border;
import com.dev.client.gui.Draw;
import com.dev.client.gui.Palette;
import com.dev.client.gui.Theme;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.StructureWorld.Found;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelData;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.IntConsumer;

public final class SeedMapScreen extends Screen {
	private static final double MIN_SCALE = 0.25;
	private static final double MAX_SCALE = 80.0;
	private static final double ZOOM_STEP = 1.2;
	private static final int PAD = 6;
	private static final int PANEL_WIDTH = 170;
	private static final int LIST_WIDTH = 180;
	private static final int ROW = 14;
	private static final int BOX_HEIGHT = 14;
	private static final int HIT_RADIUS = 9;
	private static final int SEED_LENGTH = 64;
	private static final int COORD_LENGTH = 12;
	private static final int BORDER_LENGTH = 8;
	private static final int CONTROL_ROWS = 9;
	private static final int BORDER_COLOR = 0xFFFF4040;
	private static final int OUTSIDE_SHADE = 0x60000000;
	private static final int OUTSIDE_COLOR = 0xFFFF5555;
	private static final int MARKER_COLOR = 0xFFFF3030;
	private static final double CLICK_SLOP = 3.0;
	private static final double DOT_HIT = 6.0;
	private static final int PLAYER_COLOR = 0xFF2F8CFF;
	private static final int[] GRID_STEPS = {16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768, 65536};
	private static final int GRID_MIN_PIXELS = 48;
	private static final float SMALL = 0.75F;
	private static final long FLASH_MILLIS = 2500;
	private static final List<StructureVersion> VERSIONS = List.of(StructureVersion.V1_21, StructureVersion.V1_20, StructureVersion.V1_19, StructureVersion.V1_18);
	private static final List<ResourceKey<Level>> DIMENSIONS = List.of(Level.OVERWORLD, Level.NETHER, Level.END);
	private static final Set<String> NETHER = Set.of("fortress", "bastion_remnant", "nether_fossil", "ruined_portal_nether");
	private static final Set<String> END = Set.of("end_city", "end_city_ship", "end_gateway");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final SeedMapData DATA = new SeedMapData();
	private static final SeedMapTerrain TERRAIN = new SeedMapTerrain();

	private static boolean initialized;
	private static String seedText = "";
	private static Long seed;
	private static StructureVersion version = StructureVersion.V1_21;
	private static ResourceKey<Level> dimension = Level.OVERWORLD;
	private static double centerX;
	private static double centerZ;
	private static double scale = 2.0;
	private static boolean datesExpanded;
	private static Tab tab = Tab.STRUCTURES;
	private static Long worldSeed;
	private static String locateX = "";
	private static String locateZ = "";
	private static String borderText = "";
	private static Double markX;
	private static Double markZ;
	private static ResourceKey<Level> markDimension;

	private final SeedMapViewer module;
	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private final List<int[]> blockers = new ArrayList<>();
	private List<Found> shownNow = List.of();
	private Found selected;
	private String pendingSelect;
	private Found hovered;
	private List<MapBases.Base> basesNow = List.of();
	private MapBases.Base selectedBase;
	private MapBases.Base hoveredBase;
	private Field focus = Field.NONE;
	private boolean dragging;
	private boolean dragMoved;
	private double dragDistance;
	private Slider sliding;
	private Double pendingUi;
	private double pressX;
	private final int[] sliderX = new int[Slider.values().length];
	private final int[] sliderWidth = new int[Slider.values().length];
	private float ui = 1.0F;
	private int uiWidth;
	private int uiHeight;
	private Border border;
	private int listScroll;
	private int listContent;
	private int listTop;
	private int listBottom;
	private String flash;
	private long flashAt;

	SeedMapScreen(SeedMapViewer module, Screen parent) {
		super(Component.literal("SeedMap Viewer"));
		this.module = module;
		this.parent = parent;
	}

	@Override
	protected void init() {
		Minecraft mc = Minecraft.getInstance();
		String server = BruteSeeds.server(mc);
		if (server != null) {
			LootedStructures.ensure(server);
		}
		MapBases.ensure(server);
		String saved = server != null ? BruteSeeds.get(server) : null;
		IntegratedServer local = mc.getSingleplayerServer();
		if (saved == null && local != null) {
			saved = Long.toString(local.getWorldData().worldGenOptions().seed());
		}
		OptionalLong current = saved != null ? WorldOptions.parseSeed(saved) : OptionalLong.empty();
		worldSeed = current.isPresent() ? current.getAsLong() : null;
		borderText = Integer.toString(this.module.borderRadius());
		if (!initialized) {
			initialized = true;
			if (saved != null) {
				seedText = saved;
				OptionalLong parsed = WorldOptions.parseSeed(saved);
				seed = parsed.isPresent() ? parsed.getAsLong() : null;
			}
			StructureVersion resolved = ModuleManager.get(StructureEsp.class).resolvedVersion();
			version = resolved != null && resolved != StructureVersion.AUTO ? resolved : StructureVersion.V1_21;
			centerOnPlayer(mc);
		}
	}

	private void centerOnPlayer(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		if (DIMENSIONS.contains(player.level().dimension())) {
			dimension = player.level().dimension();
		}
		centerX = player.getX();
		centerZ = player.getZ();
	}

	private double screenX(double worldX) {
		return this.width / 2.0 + (worldX - centerX) / scale;
	}

	private double screenY(double worldZ) {
		return this.height / 2.0 + (worldZ - centerZ) / scale;
	}

	private double worldX(double screenX) {
		return centerX + (screenX - this.width / 2.0) * scale;
	}

	private double worldZ(double screenY) {
		return centerZ + (screenY - this.height / 2.0) * scale;
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics = OverlayRenderer.gui(graphics);
		Palette palette = Palette.current();
		TextRenderer text = TextRenderer.gui();
		this.ui = this.module.uiScale();
		this.uiWidth = (int) Math.ceil(this.width / this.ui);
		this.uiHeight = (int) Math.ceil(this.height / this.ui);
		int uiMouseX = (int) Math.floor(mouseX / this.ui);
		int uiMouseY = (int) Math.floor(mouseY / this.ui);
		boolean overUi = overUi(uiMouseX, uiMouseY);
		this.hits.clear();
		this.blockers.clear();
		this.border = border();
		Draw.fill(graphics, 0, 0, this.width, this.height, 0xFF000000 | Theme.mix(palette.crust(), 0xFF000000, 0.25F) & 0xFFFFFF);
		Set<StructureKind> kinds = effectiveKinds();
		if (seed != null) {
			DATA.configure(seed, dimension, version);
			TERRAIN.configure(DATA.ready());
			TERRAIN.setHighlight(this.module.highlightBiomes(), this.module.highlighted());
			TERRAIN.draw(graphics, centerX, centerZ, scale, this.module.detail(), this.width, this.height);
		} else {
			TERRAIN.configure(null);
		}
		renderGrid(graphics, palette);
		renderBorder(graphics);
		SeedMapData data = DATA;
		if (seed != null && !kinds.isEmpty()) {
			data.configure(seed, dimension, version);
			data.setKinds(kinds);
			int minChunkX = Mth.floor(worldX(0)) >> 4;
			int minChunkZ = Mth.floor(worldZ(0)) >> 4;
			int maxChunkX = Mth.floor(worldX(this.width)) >> 4;
			int maxChunkZ = Mth.floor(worldZ(this.height)) >> 4;
			this.shownNow = visible(data.visible(minChunkX - 2, minChunkZ - 2, maxChunkX + 2, maxChunkZ + 2,
					Mth.floor(centerX) >> 4, Mth.floor(centerZ) >> 4), kinds);
		} else {
			this.shownNow = List.of();
		}
		this.basesNow = basesHere();
		this.hoveredBase = overUi ? null : nearestBase(mouseX, mouseY);
		this.hovered = overUi || this.hoveredBase != null ? null : nearestIcon(mouseX, mouseY);
		Spawn spawn = spawn();
		renderSpawn(graphics, spawn);
		renderStructures(graphics, palette);
		renderBases(graphics, palette);
		renderMarker(graphics, text, palette);
		renderPlayer(graphics);
		boolean overSpawn = !overUi && this.hovered == null && this.hoveredBase == null && spawn != null && isNear(spawn.pos(), mouseX, mouseY);
		graphics.pose().pushMatrix();
		graphics.pose().scale(this.ui, this.ui);
		renderControls(graphics, text, palette, uiMouseX, uiMouseY);
		renderList(graphics, text, palette, uiMouseX, uiMouseY);
		renderDetails(graphics, text, palette, uiMouseX, uiMouseY);
		renderStatus(graphics, text, palette, mouseX, mouseY, overUi);
		if (this.hoveredBase != null && !this.dragging) {
			MapBases.Base base = this.hoveredBase;
			tooltip(graphics, text, palette, baseTitle(base) + " (score " + Math.round(base.score()) + ")",
					base.x() + " / " + base.y() + " / " + base.z(), uiMouseX, uiMouseY);
		} else if (this.hovered != null && !this.dragging) {
			renderTooltip(graphics, text, palette, this.hovered, uiMouseX, uiMouseY);
		} else if (overSpawn && !this.dragging) {
			BlockPos pos = spawn.pos();
			tooltip(graphics, text, palette, spawn.predicted() ? "World Spawn (predicted)" : "World Spawn",
					pos.getX() + " / " + pos.getY() + " / " + pos.getZ(), uiMouseX, uiMouseY);
		}
		graphics.pose().popMatrix();
	}

	private Border border() {
		return MapBorder.current(Minecraft.getInstance(), dimension);
	}

	private boolean outside(Found structure) {
		BlockPos center = structure.box().getCenter();
		return this.border != null && !this.border.contains(center.getX() + 0.5, center.getZ() + 0.5);
	}

	private void renderBorder(GuiGraphics graphics) {
		if (this.border == null) {
			return;
		}
		double left = screenX(this.border.centerX() - this.border.radius());
		double right = screenX(this.border.centerX() + this.border.radius());
		double top = screenY(this.border.centerZ() - this.border.radius());
		double bottom = screenY(this.border.centerZ() + this.border.radius());
		if (right <= 0 || left >= this.width || bottom <= 0 || top >= this.height) {
			Draw.fill(graphics, 0, 0, this.width, this.height, OUTSIDE_SHADE);
			return;
		}
		int l = (int) Math.round(Math.max(-2, left));
		int r = (int) Math.round(Math.min(this.width + 2, right));
		int t = (int) Math.round(Math.max(-2, top));
		int b = (int) Math.round(Math.min(this.height + 2, bottom));
		Draw.fill(graphics, 0, 0, this.width, t, OUTSIDE_SHADE);
		Draw.fill(graphics, 0, b, this.width, this.height, OUTSIDE_SHADE);
		Draw.fill(graphics, 0, t, l, b, OUTSIDE_SHADE);
		Draw.fill(graphics, r, t, this.width, b, OUTSIDE_SHADE);
		Draw.fill(graphics, l, t, l + 1, b, BORDER_COLOR);
		Draw.fill(graphics, r - 1, t, r, b, BORDER_COLOR);
		Draw.fill(graphics, l, t, r, t + 1, BORDER_COLOR);
		Draw.fill(graphics, l, b - 1, r, b, BORDER_COLOR);
	}

	private Set<StructureKind> effectiveKinds() {
		Set<StructureKind> kinds = new HashSet<>();
		for (StructureKind kind : this.module.shown()) {
			if (inDimension(kind) && !version.hides(kind)) {
				kinds.add(kind);
			}
		}
		return kinds;
	}

	private List<Found> visible(List<Found> found, Set<StructureKind> kinds) {
		List<Found> result = new ArrayList<>();
		boolean showLooted = this.module.showLooted();
		for (Found structure : found) {
			if (!kinds.contains(structure.kind())) {
				continue;
			}
			if (!showLooted && LootedStructures.contains(structure.key()) && !structure.key().equals(selectedKey())) {
				continue;
			}
			result.add(structure);
			if (structure.key().equals(this.pendingSelect)) {
				this.selected = structure;
				this.selectedBase = null;
				this.pendingSelect = null;
			}
		}
		return result;
	}

	private String selectedKey() {
		return this.selected != null ? this.selected.key() : null;
	}

	private static boolean inDimension(StructureKind kind) {
		String path = kind.id().getPath();
		ResourceKey<Level> home = NETHER.contains(path) ? Level.NETHER : END.contains(path) ? Level.END : Level.OVERWORLD;
		return home == dimension;
	}

	private void renderGrid(GuiGraphics graphics, Palette palette) {
		int step = GRID_STEPS[GRID_STEPS.length - 1];
		for (int candidate : GRID_STEPS) {
			if (candidate / scale >= GRID_MIN_PIXELS) {
				step = candidate;
				break;
			}
		}
		int line = Theme.withAlpha(palette.text(), 0x14);
		int axis = Theme.withAlpha(palette.text(), 0x40);
		long firstX = Math.floorDiv((long) worldX(0), step) * step;
		for (long x = firstX; screenX(x) <= this.width; x += step) {
			int sx = (int) Math.round(screenX(x));
			Draw.fill(graphics, sx, 0, sx + 1, this.height, x == 0 ? axis : line);
		}
		long firstZ = Math.floorDiv((long) worldZ(0), step) * step;
		for (long z = firstZ; screenY(z) <= this.height; z += step) {
			int sy = (int) Math.round(screenY(z));
			Draw.fill(graphics, 0, sy, this.width, sy + 1, z == 0 ? axis : line);
		}
	}

	private void renderStructures(GuiGraphics graphics, Palette palette) {
		float iconScale = (scale <= 4.0 ? 1.0F : scale <= 16.0 ? 0.75F : 0.5F) * this.ui;
		int half = Math.max(3, Math.round(8 * iconScale));
		int corner = Math.max(2, Math.round(4 * iconScale));
		int cell = half * 2 + 2;
		Set<Long> taken = new HashSet<>();
		for (boolean dense : new boolean[]{false, true}) {
			for (Found structure : this.shownNow) {
				if (SeedMapViewer.DENSE.contains(structure.kind().id().getPath()) == dense) {
					drawStructure(graphics, palette, structure, iconScale, half, corner, cell, taken);
				}
			}
		}
	}

	private void drawStructure(GuiGraphics graphics, Palette palette, Found structure, float iconScale, int half, int corner, int cell, Set<Long> taken) {
		BlockPos center = structure.box().getCenter();
		int x = (int) Math.round(screenX(center.getX() + 0.5));
		int y = (int) Math.round(screenY(center.getZ() + 0.5));
		if (x < -half || y < -half || x > this.width + half || y > this.height + half) {
			return;
		}
		boolean marked = structure == this.hovered || structure.key().equals(selectedKey());
		long cellKey = (long) Math.floorDiv(x, cell) << 32 | Math.floorDiv(y, cell) & 0xFFFFFFFFL;
		if (!taken.add(cellKey) && !marked) {
			return;
		}
		boolean looted = LootedStructures.contains(structure.key());
		Draw.fill(graphics, x - half - 1, y - half - 1, x + half + 1, y + half + 1, Theme.withAlpha(palette.crust(), 0xB0));
		graphics.pose().pushMatrix();
		graphics.pose().translate(x - half, y - half);
		graphics.pose().scale(iconScale, iconScale);
		graphics.renderItem(new ItemStack(structure.kind().icon()), 0, 0);
		graphics.pose().popMatrix();
		boolean outside = outside(structure);
		if (looted || outside) {
			Draw.fill(graphics, x - half, y - half, x + half, y + half, outside ? 0xB0000000 : 0x90000000);
		}
		if (looted) {
			Draw.fill(graphics, x + half - corner, y - half, x + half, y - half + corner, 0xFF55FF55);
		}
		if (outside) {
			Draw.fill(graphics, x - half, y + half - corner, x - half + corner, y + half, OUTSIDE_COLOR);
		}
		boolean isSelected = structure.key().equals(selectedKey());
		if (marked) {
			graphics.renderOutline(x - half - 2, y - half - 2, half * 2 + 4, half * 2 + 4, isSelected ? palette.accent() : palette.text());
		}
	}

	private void renderPlayer(GuiGraphics graphics) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.level().dimension() != dimension) {
			return;
		}
		float x = (float) screenX(player.getX());
		float y = (float) screenY(player.getZ());
		dot(graphics, x, y, 5 * this.ui, 0xFF000000);
		dot(graphics, x, y, 4 * this.ui, 0xFFFFFFFF);
		dot(graphics, x, y, 3 * this.ui, PLAYER_COLOR);
	}

	private static void dot(GuiGraphics graphics, float x, float y, float radius, int color) {
		Draw.roundedRect(graphics, x - radius, y - radius, radius * 2, radius * 2, radius, color);
	}

	private Spawn spawn() {
		if (seed == null || dimension != Level.OVERWORLD) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && seed.equals(worldSeed)) {
			LevelData.RespawnData data = mc.level.getLevelData().getRespawnData();
			if (data.dimension() == Level.OVERWORLD) {
				return new Spawn(data.pos(), false);
			}
		}
		BlockPos predicted = DATA.predictedSpawn();
		return predicted == null ? null : new Spawn(predicted, true);
	}

	private boolean isNear(BlockPos pos, double mouseX, double mouseY) {
		double dx = screenX(pos.getX() + 0.5) - mouseX;
		double dy = screenY(pos.getZ() + 0.5) - mouseY;
		double radius = HIT_RADIUS * this.ui;
		return dx * dx + dy * dy <= radius * radius;
	}

	private void renderSpawn(GuiGraphics graphics, Spawn spawn) {
		if (spawn == null) {
			return;
		}
		int x = (int) Math.round(screenX(spawn.pos().getX() + 0.5));
		int y = (int) Math.round(screenY(spawn.pos().getZ() + 0.5));
		int half = Math.max(3, Math.round(8 * this.ui));
		if (x < -half - 1 || y < -half - 1 || x > this.width + half + 1 || y > this.height + half + 1) {
			return;
		}
		Draw.fill(graphics, x - half - 1, y - half - 1, x + half + 1, y + half + 1, 0xB0000000);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x - half, y - half);
		graphics.pose().scale(this.ui, this.ui);
		graphics.renderItem(new ItemStack(Items.COMPASS), 0, 0);
		graphics.pose().popMatrix();
	}

	public static double[] marker(ResourceKey<Level> dimension) {
		return markX == null || markDimension != dimension ? null : new double[]{markX, markZ};
	}

	private void renderMarker(GuiGraphics graphics, TextRenderer text, Palette palette) {
		if (markX == null || markDimension != dimension) {
			return;
		}
		float x = (float) screenX(markX);
		float y = (float) screenY(markZ);
		dot(graphics, x, y, 4 * this.ui, 0xFF000000);
		dot(graphics, x, y, 3 * this.ui, MARKER_COLOR);
		TextRenderer small = text.scaled(SMALL * this.ui);
		String label = coord(markX) + ", " + coord(markZ);
		int labelWidth = small.width(label);
		int labelX = Math.round(x - labelWidth / 2.0F);
		int labelY = Math.round(y - 7 * this.ui) - small.lineHeight();
		Draw.fill(graphics, labelX - 2, labelY - 1, labelX + labelWidth + 2, labelY + small.lineHeight() + 1, 0xA0000000);
		small.draw(graphics, label, labelX, labelY, palette.text(), false);
	}

	private void renderControls(GuiGraphics graphics, TextRenderer text, Palette palette, int mouseX, int mouseY) {
		int x = PAD;
		int y = PAD;
		int width = PANEL_WIDTH;
		int height = PAD * 2 + ROW + (BOX_HEIGHT + 4) * CONTROL_ROWS;
		panel(graphics, palette, x, y, width, height);
		int inner = x + PAD;
		int innerWidth = width - PAD * 2;
		int rowY = y + PAD;
		text.draw(graphics, "SeedMap Viewer", inner, rowY + (ROW - text.lineHeight()) / 2 + 1, palette.accent(), false);
		rowY += ROW;

		TextRenderer small = text.scaled(SMALL);
		textBox(graphics, small, palette, inner, rowY, innerWidth, Field.SEED, "Seed...");
		rowY += BOX_HEIGHT + 4;

		int half = (innerWidth - 4) / 2;
		button(graphics, small, palette, inner, rowY, half, "Apply", true, mouseX, mouseY, button -> applySeed());
		button(graphics, small, palette, inner + half + 4, rowY, half, "Save For Server", false, mouseX, mouseY, button -> saveSeed());
		rowY += BOX_HEIGHT + 4;

		cycle(graphics, small, palette, inner, rowY, innerWidth, "Version", version.toString(), mouseX, mouseY, button -> {
			int index = VERSIONS.indexOf(version);
			version = VERSIONS.get(Math.floorMod(index + (button == 1 ? -1 : 1), VERSIONS.size()));
			this.selected = null;
			this.selectedBase = null;
		});
		rowY += BOX_HEIGHT + 4;

		cycle(graphics, small, palette, inner, rowY, innerWidth, "Dimension", dimensionName(dimension), mouseX, mouseY, button -> {
			int index = DIMENSIONS.indexOf(dimension);
			dimension = DIMENSIONS.get(Math.floorMod(index + (button == 1 ? -1 : 1), DIMENSIONS.size()));
			this.selected = null;
			this.selectedBase = null;
			this.listScroll = 0;
		});
		rowY += BOX_HEIGHT + 4;

		int box = (innerWidth - 8) * 3 / 10;
		textBox(graphics, small, palette, inner, rowY, box, Field.X, "X");
		textBox(graphics, small, palette, inner + box + 4, rowY, box, Field.Z, "Z");
		button(graphics, small, palette, inner + box * 2 + 8, rowY, innerWidth - box * 2 - 8, "Locate", true, mouseX, mouseY, button -> locate());
		rowY += BOX_HEIGHT + 4;

		int detail = this.module.detail();
		slider(graphics, small, palette, inner, rowY, innerWidth, "Detail " + detail,
				(detail - SeedMapViewer.MIN_DETAIL) / (float) (SeedMapViewer.MAX_DETAIL - SeedMapViewer.MIN_DETAIL),
				SeedMapViewer.MAX_DETAIL - SeedMapViewer.MIN_DETAIL, Slider.DETAIL, mouseX, mouseY);
		rowY += BOX_HEIGHT + 4;

		double uiScale = this.pendingUi != null ? this.pendingUi : this.module.uiScale();
		slider(graphics, small, palette, inner, rowY, innerWidth, String.format(Locale.ROOT, "UI Scale %.2fx", uiScale),
				(float) ((uiScale - SeedMapViewer.MIN_UI_SCALE) / (SeedMapViewer.MAX_UI_SCALE - SeedMapViewer.MIN_UI_SCALE)), 0, Slider.UI_SCALE,
				mouseX, mouseY);
		rowY += BOX_HEIGHT + 4;

		int cycleWidth = innerWidth * 11 / 20;
		cycle(graphics, small, palette, inner, rowY, cycleWidth, "Border", this.module.borderMode().toString(), mouseX, mouseY,
				button -> cycleBorder(button == 1 ? -1 : 1));
		String borderHint = switch (this.module.borderMode()) {
			case OFF -> "No border";
			case AUTO -> this.border != null ? "±" + Math.round(this.border.radius()) : "None found";
			case CUSTOM -> "Radius...";
		};
		textBox(graphics, small, palette, inner + cycleWidth + 4, rowY, innerWidth - cycleWidth - 4, Field.BORDER, borderHint);
		rowY += BOX_HEIGHT + 4;

		boolean marked = markX != null;
		int centerWidth = marked ? half : innerWidth;
		button(graphics, small, palette, inner, rowY, centerWidth, "Center On Me", false, mouseX, mouseY, button -> {
			centerOnPlayer(Minecraft.getInstance());
			this.selected = null;
			this.selectedBase = null;
		});
		if (marked) {
			button(graphics, small, palette, inner + half + 4, rowY, half, "Clear Dot", false, mouseX, mouseY, button -> {
				markX = null;
				markZ = null;
				markDimension = null;
			});
		}
		this.blockers.add(new int[]{x, y, width, height});
	}

	private void slider(GuiGraphics graphics, TextRenderer small, Palette palette, int x, int y, int width, String label, float fraction, int ticks,
			Slider slider, int mouseX, int mouseY) {
		small.draw(graphics, label, x, y + (BOX_HEIGHT - small.lineHeight()) / 2 + 1, palette.subtext0(), false);
		int trackX = x + width / 2;
		int trackWidth = width - width / 2 - 4;
		this.sliderX[slider.ordinal()] = trackX;
		this.sliderWidth[slider.ordinal()] = trackWidth;
		int trackY = y + BOX_HEIGHT / 2;
		boolean over = isOver(trackX - 4, y, trackWidth + 8, BOX_HEIGHT, mouseX, mouseY);
		int knob = trackX + Math.round(Mth.clamp(fraction, 0.0F, 1.0F) * trackWidth);
		Draw.fill(graphics, trackX, trackY - 1, trackX + trackWidth, trackY + 1, palette.button());
		Draw.fill(graphics, trackX, trackY - 1, knob, trackY + 1, palette.accent());
		for (int step = 0; ticks > 0 && step <= ticks; step++) {
			int tick = trackX + Math.round(step / (float) ticks * trackWidth);
			Draw.fill(graphics, tick, trackY + 2, tick + 1, trackY + 4, palette.button());
		}
		Draw.roundedRect(graphics, knob - 3, trackY - 4, 6, 8, 2, over || this.sliding == slider ? palette.text() : palette.accent());
		this.hits.add(new Hit(trackX - 4, y, trackWidth + 8, BOX_HEIGHT, button -> {
			this.sliding = slider;
			setSlider(slider, this.pressX);
		}, false));
	}

	private void setSlider(Slider slider, double mouseX) {
		float fraction = Mth.clamp((float) ((mouseX - this.sliderX[slider.ordinal()]) / Math.max(1, this.sliderWidth[slider.ordinal()])), 0.0F, 1.0F);
		if (slider == Slider.DETAIL) {
			this.module.setDetail(SeedMapViewer.MIN_DETAIL + Math.round(fraction * (SeedMapViewer.MAX_DETAIL - SeedMapViewer.MIN_DETAIL)));
		} else {
			double value = SeedMapViewer.MIN_UI_SCALE + fraction * (SeedMapViewer.MAX_UI_SCALE - SeedMapViewer.MIN_UI_SCALE);
			this.pendingUi = Math.round(value * 20.0) / 20.0;
		}
	}

	private void cycleBorder(int direction) {
		SeedMapViewer.BorderMode[] modes = SeedMapViewer.BorderMode.values();
		SeedMapViewer.BorderMode next = modes[Math.floorMod(this.module.borderMode().ordinal() + direction, modes.length)];
		this.module.setBorderMode(next);
		borderText = Integer.toString(this.module.borderRadius());
	}

	private void customBorder() {
		if (this.module.borderMode() != SeedMapViewer.BorderMode.CUSTOM) {
			if (this.border != null) {
				this.module.setBorderRadius((int) Math.round(this.border.radius()));
			}
			this.module.setBorderMode(SeedMapViewer.BorderMode.CUSTOM);
		}
		borderText = Integer.toString(this.module.borderRadius());
	}

	private void textBox(GuiGraphics graphics, TextRenderer small, Palette palette, int x, int y, int width, Field field, String placeholder) {
		boolean focused = this.focus == field;
		String value = text(field);
		Draw.roundedPanel(graphics, x, y, width, BOX_HEIGHT, palette.crust(), focused ? palette.accent() : palette.button());
		String shown = value.isEmpty() && !focused ? placeholder : value + (focused && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "");
		while (small.width(shown) > width - 8 && shown.length() > 1) {
			shown = shown.substring(1);
		}
		small.draw(graphics, shown, x + 4, y + (BOX_HEIGHT - small.lineHeight()) / 2 + 1,
				value.isEmpty() && !focused ? palette.overlay0() : palette.text(), false);
		this.hits.add(new Hit(x, y, width, BOX_HEIGHT, button -> {
			if (field == Field.BORDER) {
				customBorder();
			}
			this.focus = field;
		}, true));
	}

	private int controlsBottom() {
		return PAD + PAD * 2 + ROW + (BOX_HEIGHT + 4) * CONTROL_ROWS;
	}

	private void renderList(GuiGraphics graphics, TextRenderer text, Palette palette, int mouseX, int mouseY) {
		int x = this.uiWidth - PAD - LIST_WIDTH;
		int y = PAD;
		int height = this.uiHeight - PAD * 2 - BOX_HEIGHT - PAD;
		panel(graphics, palette, x, y, LIST_WIDTH, height);
		this.blockers.add(new int[]{x, y, LIST_WIDTH, height});
		TextRenderer small = text.scaled(SMALL);
		int inner = x + PAD;
		int innerWidth = LIST_WIDTH - PAD * 2;
		int half = (innerWidth - 4) / 2;
		int third = (innerWidth - 8) / 3;
		Map<String, Long> looted = LootedStructures.all();
		tab(graphics, small, palette, inner, y + PAD, third, "Structures", tab == Tab.STRUCTURES, mouseX, mouseY, () -> showTab(Tab.STRUCTURES));
		tab(graphics, small, palette, inner + third + 4, y + PAD, third, "Looted " + looted.size(), tab == Tab.LOOTED, mouseX, mouseY,
				() -> showTab(Tab.LOOTED));
		tab(graphics, small, palette, inner + (third + 4) * 2, y + PAD, innerWidth - (third + 4) * 2, "Biomes", tab == Tab.BIOMES, mouseX, mouseY,
				() -> showTab(Tab.BIOMES));
		int rowY = y + PAD + BOX_HEIGHT + 4;
		if (tab == Tab.STRUCTURES) {
			checkbox(graphics, small, palette, inner, rowY, half, "Show Looted", this.module.showLooted(), mouseX, mouseY,
					() -> this.module.setShowLooted(!this.module.showLooted()));
			checkbox(graphics, small, palette, inner + half + 4, rowY, half, "Show Bases", this.module.showBases(), mouseX, mouseY,
					() -> this.module.setShowBases(!this.module.showBases()));
			rowY += ROW;
			button(graphics, small, palette, inner, rowY, half, "All", false, mouseX, mouseY, button -> setAll(true));
			button(graphics, small, palette, inner + half + 4, rowY, half, "None", false, mouseX, mouseY, button -> setAll(false));
			rowY += BOX_HEIGHT + 4;
		} else if (tab == Tab.BIOMES) {
			checkbox(graphics, small, palette, inner, rowY, innerWidth, "Highlight Biomes", this.module.highlightBiomes(), mouseX, mouseY,
					() -> this.module.setHighlightBiomes(!this.module.highlightBiomes()));
			rowY += ROW;
			button(graphics, small, palette, inner, rowY, half, "All", false, mouseX, mouseY, button -> setAllBiomes(true));
			button(graphics, small, palette, inner + half + 4, rowY, half, "None", false, mouseX, mouseY, button -> setAllBiomes(false));
			rowY += BOX_HEIGHT + 4;
		}
		this.listTop = rowY;
		this.listBottom = y + height - PAD;
		graphics.enableScissor(inner, this.listTop, inner + innerWidth, this.listBottom);
		int rowTop = this.listTop - this.listScroll;
		if (tab == Tab.BIOMES) {
			for (MapBiome biome : biomesHere()) {
				if (rowTop + ROW > this.listTop && rowTop < this.listBottom) {
					boolean checked = this.module.isHighlighted(biome);
					boolean over = isOver(inner, rowTop, innerWidth, ROW, mouseX, mouseY) && mouseY >= this.listTop && mouseY < this.listBottom;
					if (over) {
						Draw.fill(graphics, inner, rowTop, inner + innerWidth, rowTop + ROW, Theme.withAlpha(palette.button(), 0x90));
					}
					drawCheck(graphics, palette, inner + 1, rowTop + 3, checked);
					Draw.fill(graphics, inner + 13, rowTop + 3, inner + 21, rowTop + 11, 0xFF000000);
					Draw.fill(graphics, inner + 14, rowTop + 4, inner + 20, rowTop + 10, biome.color());
					small.draw(graphics, biome.name(), inner + 25, rowTop + (ROW - small.lineHeight()) / 2 + 1,
							over ? palette.accent() : checked ? palette.text() : palette.subtext0(), false);
					if (over) {
						this.hits.add(new Hit(inner, rowTop, innerWidth, ROW, button -> toggleBiome(biome), false));
					}
				}
				rowTop += ROW;
			}
		} else if (tab == Tab.LOOTED) {
			List<Map.Entry<String, Long>> entries = new ArrayList<>(looted.entrySet());
			entries.sort(Map.Entry.<String, Long>comparingByValue().reversed());
			if (entries.isEmpty()) {
				small.draw(graphics, "Nothing looted yet.", inner, rowTop + 2, palette.subtext0(), false);
			}
			int entryHeight = ROW * 2;
			for (Map.Entry<String, Long> entry : entries) {
				LootKey key = LootKey.parse(entry.getKey());
				if (key == null) {
					continue;
				}
				boolean visible = rowTop + entryHeight > this.listTop && rowTop < this.listBottom;
				if (visible) {
					boolean over = isOver(inner, rowTop, innerWidth, entryHeight - 2, mouseX, mouseY) && mouseY >= this.listTop && mouseY < this.listBottom;
					Draw.fill(graphics, inner, rowTop, inner + innerWidth, rowTop + entryHeight - 2, Theme.withAlpha(palette.button(), over ? 0x90 : 0x40));
					graphics.pose().pushMatrix();
					graphics.pose().translate(inner + 2, rowTop + 5);
					graphics.pose().scale(0.75F, 0.75F);
					graphics.renderItem(new ItemStack(key.kind().icon()), 0, 0);
					graphics.pose().popMatrix();
					small.draw(graphics, key.kind().name(), inner + 17, rowTop + 2, over ? palette.accent() : palette.text(), false);
					String where = key.x() + ", " + key.z() + (key.dimension() != dimension ? " (" + dimensionName(key.dimension()) + ")" : "");
					small.draw(graphics, where, inner + 17, rowTop + 2 + small.lineHeight() + 1, palette.subtext0(), false);
					if (over && mouseY >= this.listTop && mouseY < this.listBottom) {
						int top = rowTop;
						this.hits.add(new Hit(inner, Math.max(top, this.listTop), innerWidth, Math.min(top + entryHeight - 2, this.listBottom) - Math.max(top, this.listTop),
								button -> goTo(key, entry.getKey()), false));
					}
				}
				rowTop += entryHeight;
			}
		} else {
			List<StructureKind> kinds = new ArrayList<>();
			for (StructureKind kind : StructureKind.REGISTRY) {
				if (inDimension(kind)) {
					kinds.add(kind);
				}
			}
			kinds.sort(Comparator.comparing(StructureKind::name));
			for (StructureKind kind : kinds) {
				if (rowTop + ROW > this.listTop && rowTop < this.listBottom) {
					boolean hidden = version.hides(kind);
					boolean checked = this.module.isShown(kind);
					boolean over = !hidden && isOver(inner, rowTop, innerWidth, ROW, mouseX, mouseY) && mouseY >= this.listTop && mouseY < this.listBottom;
					if (over) {
						Draw.fill(graphics, inner, rowTop, inner + innerWidth, rowTop + ROW, Theme.withAlpha(palette.button(), 0x90));
					}
					drawCheck(graphics, palette, inner + 1, rowTop + 3, checked && !hidden);
					graphics.pose().pushMatrix();
					graphics.pose().translate(inner + 12, rowTop + 1);
					graphics.pose().scale(0.75F, 0.75F);
					graphics.renderItem(new ItemStack(kind.icon()), 0, 0);
					graphics.pose().popMatrix();
					String name = hidden ? kind.name() + " (newer)" : kind.name();
					small.draw(graphics, name, inner + 27, rowTop + (ROW - small.lineHeight()) / 2 + 1,
							hidden ? palette.overlay0() : over ? palette.accent() : checked ? palette.text() : palette.subtext0(), false);
					if (over) {
						this.hits.add(new Hit(inner, rowTop, innerWidth, ROW, button -> this.module.toggleShown(kind), false));
					}
				}
				rowTop += ROW;
			}
		}
		graphics.disableScissor();
		this.listContent = rowTop + this.listScroll - this.listTop;
		this.listScroll = Mth.clamp(this.listScroll, 0, Math.max(0, this.listContent - (this.listBottom - this.listTop)));
	}

	private void showTab(Tab next) {
		tab = next;
		this.listScroll = 0;
	}

	private static List<MapBiome> biomesHere() {
		List<MapBiome> biomes = new ArrayList<>();
		for (MapBiome biome : MapBiome.REGISTRY) {
			if (biome.dimension() == dimension) {
				biomes.add(biome);
			}
		}
		biomes.sort(Comparator.comparing(MapBiome::name));
		return biomes;
	}

	private void toggleBiome(MapBiome biome) {
		this.module.toggleHighlighted(biome);
		if (this.module.isHighlighted(biome) && !this.module.highlightBiomes()) {
			this.module.setHighlightBiomes(true);
		}
	}

	private void setAllBiomes(boolean on) {
		Set<MapBiome> biomes = new HashSet<>(this.module.highlighted());
		for (MapBiome biome : MapBiome.REGISTRY) {
			if (biome.dimension() == dimension) {
				if (on) {
					biomes.add(biome);
				} else {
					biomes.remove(biome);
				}
			}
		}
		this.module.setHighlighted(biomes);
	}

	private void setAll(boolean on) {
		Set<StructureKind> kinds = new HashSet<>(this.module.shown());
		for (StructureKind kind : StructureKind.REGISTRY) {
			if (inDimension(kind)) {
				if (on) {
					kinds.add(kind);
				} else {
					kinds.remove(kind);
				}
			}
		}
		this.module.setShown(kinds);
	}

	private void goTo(LootKey key, String fullKey) {
		dimension = key.dimension();
		centerX = key.x();
		centerZ = key.z();
		scale = Math.min(scale, 2.0);
		this.selected = null;
		this.selectedBase = null;
		this.pendingSelect = fullKey;
		if (!this.module.isShown(key.kind())) {
			this.module.toggleShown(key.kind());
		}
		if (!this.module.showLooted()) {
			this.module.setShowLooted(true);
		}
	}

	private List<MapBases.Base> basesHere() {
		String here = dimension.identifier().toString();
		boolean show = this.module.showBases();
		List<MapBases.Base> result = new ArrayList<>();
		for (MapBases.Base base : MapBases.all()) {
			boolean chosen = this.selectedBase != null && base.key().equals(this.selectedBase.key());
			if (base.dimension().equals(here) && (show || chosen)) {
				result.add(base);
			}
		}
		if (this.selectedBase != null) {
			MapBases.Base fresh = MapBases.get(this.selectedBase.key());
			this.selectedBase = fresh;
		}
		return result;
	}

	private MapBases.Base nearestBase(double mouseX, double mouseY) {
		MapBases.Base best = null;
		double bestDistance = HIT_RADIUS * this.ui * HIT_RADIUS * this.ui;
		for (MapBases.Base base : this.basesNow) {
			double dx = screenX(base.x() + 0.5) - mouseX;
			double dy = screenY(base.z() + 0.5) - mouseY;
			double distance = dx * dx + dy * dy;
			if (distance <= bestDistance) {
				bestDistance = distance;
				best = base;
			}
		}
		return best;
	}

	private static String baseTitle(MapBases.Base base) {
		return base.looted() != null ? "Looted base" : "Possible base";
	}

	private int baseColor(MapBases.Base base) {
		BaseFinder finder = ModuleManager.get(BaseFinder.class);
		return base.looted() != null ? BaseFinder.LOOTED_COLOR : finder.baseColor();
	}

	private void renderBases(GuiGraphics graphics, Palette palette) {
		float iconScale = (scale <= 4.0 ? 1.0F : scale <= 16.0 ? 0.75F : 0.5F) * this.ui;
		int half = Math.max(3, Math.round(8 * iconScale));
		for (MapBases.Base base : this.basesNow) {
			int x = (int) Math.round(screenX(base.x() + 0.5));
			int y = (int) Math.round(screenY(base.z() + 0.5));
			if (x < -half - 2 || y < -half - 2 || x > this.width + half + 2 || y > this.height + half + 2) {
				continue;
			}
			int color = baseColor(base);
			Draw.fill(graphics, x - half - 2, y - half - 2, x + half + 2, y + half + 2, color);
			Draw.fill(graphics, x - half - 1, y - half - 1, x + half + 1, y + half + 1, Theme.withAlpha(palette.crust(), 0xD0));
			graphics.pose().pushMatrix();
			graphics.pose().translate(x - half, y - half);
			graphics.pose().scale(iconScale, iconScale);
			graphics.renderItem(new ItemStack(Items.CHEST), 0, 0);
			graphics.pose().popMatrix();
			if (base.looted() != null) {
				Draw.fill(graphics, x - half, y - half, x + half, y + half, 0x90000000 | BaseFinder.LOOTED_COLOR & 0xFFFFFF);
			}
			boolean chosen = this.selectedBase != null && base.key().equals(this.selectedBase.key());
			if (chosen || base == this.hoveredBase) {
				graphics.renderOutline(x - half - 3, y - half - 3, half * 2 + 6, half * 2 + 6, chosen ? palette.accent() : palette.text());
			}
		}
	}

	private void renderBaseDetails(GuiGraphics graphics, TextRenderer text, Palette palette, int mouseX, int mouseY, MapBases.Base base) {
		TextRenderer small = text.scaled(SMALL);
		boolean looted = base.looted() != null;
		LocalPlayer player = Minecraft.getInstance().player;
		boolean here = player != null && player.level().dimension() == dimension;
		boolean hasReasons = !base.reasons().isEmpty();
		int lines = 2 + (hasReasons ? 1 : 0) + (here ? 1 : 0) + (looted ? 1 : 0) + (looted && datesExpanded ? 1 : 0);
		int x = PAD;
		int y = controlsBottom() + PAD;
		int width = PANEL_WIDTH;
		int height = PAD * 2 + ROW + lines * (small.lineHeight() + 3) + 4 + BOX_HEIGHT * 2 + 4;
		panel(graphics, palette, x, y, width, height);
		this.blockers.add(new int[]{x, y, width, height});
		int inner = x + PAD;
		int innerWidth = width - PAD * 2;
		graphics.pose().pushMatrix();
		graphics.pose().translate(inner, y + PAD - 1);
		graphics.pose().scale(0.75F, 0.75F);
		graphics.renderItem(new ItemStack(Items.CHEST), 0, 0);
		graphics.pose().popMatrix();
		text.draw(graphics, baseTitle(base), inner + 15, y + PAD + (ROW - text.lineHeight()) / 2, looted ? BaseFinder.LOOTED_COLOR : palette.accent(), false);
		Draw.cross(graphics, x + width - PAD - Draw.CHEVRON_SIZE, y + PAD + 2, isOver(x + width - PAD - 8, y + PAD - 2, 10, 10, mouseX, mouseY)
				? palette.text() : palette.overlay0());
		this.hits.add(new Hit(x + width - PAD - 8, y + PAD - 2, 10, 10, button -> this.selectedBase = null, false));
		int lineY = y + PAD + ROW;
		int step = small.lineHeight() + 3;
		small.draw(graphics, "X " + base.x() + "  Y " + base.y() + "  Z " + base.z(), inner, lineY, palette.text(), false);
		lineY += step;
		String found = "Score " + Math.round(base.score()) + (base.time() > 0L ? "  ·  found " + DATE.format(Instant.ofEpochMilli(base.time())) : "");
		small.draw(graphics, fit(small, found, innerWidth), inner, lineY, palette.subtext0(), false);
		lineY += step;
		if (hasReasons) {
			small.draw(graphics, fit(small, String.join(", ", base.reasons()), innerWidth), inner, lineY, palette.subtext0(), false);
			lineY += step;
		}
		if (here) {
			double dx = base.x() + 0.5 - player.getX();
			double dz = base.z() + 0.5 - player.getZ();
			small.draw(graphics, Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocks away", inner, lineY, palette.subtext0(), false);
			lineY += step;
		}
		if (looted) {
			String arrow = datesExpanded ? "v " : "> ";
			boolean over = isOver(inner, lineY - 1, innerWidth, step, mouseX, mouseY);
			small.draw(graphics, arrow + "Looted", inner, lineY, over ? palette.accent() : BaseFinder.LOOTED_COLOR, false);
			this.hits.add(new Hit(inner, lineY - 1, innerWidth, step, button -> datesExpanded = !datesExpanded, false));
			lineY += step;
			if (datesExpanded) {
				small.draw(graphics, "On " + DATE.format(Instant.ofEpochMilli(base.looted())), inner + 8, lineY, palette.subtext0(), false);
				lineY += step;
			}
		}
		lineY += 4;
		int half = (innerWidth - 4) / 2;
		String key = base.key();
		button(graphics, small, palette, inner, lineY, half, looted ? "Unmark Looted" : "Mark Looted", false, mouseX, mouseY,
				button -> MapBases.setLooted(key, !looted));
		button(graphics, small, palette, inner + half + 4, lineY, half, "Copy Coords", false, mouseX, mouseY, button -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(base.x() + " " + base.y() + " " + base.z());
			flash("Copied " + base.x() + " " + base.y() + " " + base.z());
		});
		lineY += BOX_HEIGHT + 4;
		button(graphics, small, palette, inner, lineY, innerWidth, "Forget Base", false, mouseX, mouseY, button -> {
			MapBases.remove(key);
			this.selectedBase = null;
			flash("Removed the base from the map.");
		});
	}

	private static String fit(TextRenderer text, String value, int width) {
		if (text.width(value) <= width) {
			return value;
		}
		String cut = value;
		while (!cut.isEmpty() && text.width(cut + "...") > width) {
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut + "...";
	}

	private void renderDetails(GuiGraphics graphics, TextRenderer text, Palette palette, int mouseX, int mouseY) {
		if (this.selectedBase != null) {
			renderBaseDetails(graphics, text, palette, mouseX, mouseY, this.selectedBase);
			return;
		}
		Found structure = this.selected;
		if (structure == null) {
			return;
		}
		TextRenderer small = text.scaled(SMALL);
		String key = structure.key();
		Long lootedAt = LootedStructures.lootedAt(key);
		boolean looted = lootedAt != null;
		BlockPos center = structure.box().getCenter();
		LocalPlayer player = Minecraft.getInstance().player;
		boolean here = player != null && player.level().dimension() == dimension;
		boolean outside = outside(structure);
		int lines = 2 + (here ? 1 : 0) + (outside ? 1 : 0) + (looted ? 1 : 0) + (looted && datesExpanded ? 1 : 0);
		int x = PAD;
		int y = controlsBottom() + PAD;
		int width = PANEL_WIDTH;
		int height = PAD * 2 + ROW + lines * (small.lineHeight() + 3) + 4 + BOX_HEIGHT;
		panel(graphics, palette, x, y, width, height);
		this.blockers.add(new int[]{x, y, width, height});
		int inner = x + PAD;
		int innerWidth = width - PAD * 2;
		graphics.pose().pushMatrix();
		graphics.pose().translate(inner, y + PAD - 1);
		graphics.pose().scale(0.75F, 0.75F);
		graphics.renderItem(new ItemStack(structure.kind().icon()), 0, 0);
		graphics.pose().popMatrix();
		text.draw(graphics, structure.kind().name(), inner + 15, y + PAD + (ROW - text.lineHeight()) / 2, palette.accent(), false);
		Draw.cross(graphics, x + width - PAD - Draw.CHEVRON_SIZE, y + PAD + 2, isOver(x + width - PAD - 8, y + PAD - 2, 10, 10, mouseX, mouseY)
				? palette.text() : palette.overlay0());
		this.hits.add(new Hit(x + width - PAD - 8, y + PAD - 2, 10, 10, button -> {
			this.selected = null;
			this.selectedBase = null;
		}, false));
		int lineY = y + PAD + ROW;
		int step = small.lineHeight() + 3;
		small.draw(graphics, "X " + center.getX() + "  Y " + center.getY() + "  Z " + center.getZ(), inner, lineY, palette.text(), false);
		lineY += step;
		small.draw(graphics, "Chunk " + structure.chunk().x + ", " + structure.chunk().z, inner, lineY, palette.subtext0(), false);
		lineY += step;
		if (here) {
			double dx = center.getX() + 0.5 - player.getX();
			double dz = center.getZ() + 0.5 - player.getZ();
			small.draw(graphics, Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocks away", inner, lineY, palette.subtext0(), false);
			lineY += step;
		}
		if (outside) {
			small.draw(graphics, "Outside the world border", inner, lineY, OUTSIDE_COLOR, false);
			lineY += step;
		}
		if (looted) {
			String arrow = datesExpanded ? "v " : "> ";
			boolean over = isOver(inner, lineY - 1, innerWidth, step, mouseX, mouseY);
			small.draw(graphics, arrow + "Looted", inner, lineY, over ? palette.accent() : 0xFF55FF55, false);
			this.hits.add(new Hit(inner, lineY - 1, innerWidth, step, button -> datesExpanded = !datesExpanded, false));
			lineY += step;
			if (datesExpanded) {
				String when = lootedAt == LootedStructures.UNKNOWN_TIME ? "Date unknown (logged before dates were saved)" : "On " + DATE.format(Instant.ofEpochMilli(lootedAt));
				small.draw(graphics, when, inner + 8, lineY, palette.subtext0(), false);
				lineY += step;
			}
		}
		lineY += 4;
		int half = (innerWidth - 4) / 2;
		boolean canSave = BruteSeeds.server(Minecraft.getInstance()) != null;
		button(graphics, small, palette, inner, lineY, half, looted ? "Unmark Looted" : "Mark Looted", false, mouseX, mouseY, button -> {
			if (!canSave) {
				flash("Join a world first to keep a looted list.");
			} else if (LootedStructures.contains(key)) {
				LootedStructures.remove(key);
			} else {
				LootedStructures.add(key);
			}
		});
		button(graphics, small, palette, inner + half + 4, lineY, half, "Copy Coords", false, mouseX, mouseY, button -> {
			Minecraft.getInstance().keyboardHandler.setClipboard(center.getX() + " " + center.getY() + " " + center.getZ());
			flash("Copied " + center.getX() + " " + center.getY() + " " + center.getZ());
		});
	}

	private void renderStatus(GuiGraphics graphics, TextRenderer text, Palette palette, int mouseX, int mouseY, boolean overUi) {
		TextRenderer small = text.scaled(SMALL);
		StringBuilder line = new StringBuilder();
		if (!overUi) {
			int x = Mth.floor(worldX(mouseX));
			int z = Mth.floor(worldZ(mouseY));
			line.append("X ").append(x).append("  Z ").append(z).append("  ·  Chunk ").append(x >> 4).append(", ").append(z >> 4).append("  ·  ");
			MapBiome biome = seed != null ? TERRAIN.biomeAt(worldX(mouseX), worldZ(mouseY)) : null;
			if (biome != null) {
				line.append(biome.name()).append("  ·  ");
			}
		}
		line.append(scale >= 1.0 ? String.format(Locale.ROOT, "%.0f blocks/px", scale) : String.format(Locale.ROOT, "%.2f blocks/px", scale));
		String status = status();
		if (status != null) {
			line.append("  ·  ").append(status);
		}
		String content = line.toString();
		int width = small.width(content) + PAD * 2;
		int y = this.uiHeight - PAD - BOX_HEIGHT;
		panel(graphics, palette, PAD, y, width, BOX_HEIGHT);
		small.draw(graphics, content, PAD * 2, y + (BOX_HEIGHT - small.lineHeight()) / 2 + 1, palette.text(), false);
		this.blockers.add(new int[]{PAD, y, width, BOX_HEIGHT});
	}

	private String status() {
		if (this.flash != null && System.currentTimeMillis() - this.flashAt < FLASH_MILLIS) {
			return this.flash;
		}
		if (seed == null) {
			return "Type a seed and press Apply";
		}
		SeedMapData data = DATA;
		if (DATA.isFailed()) {
			return "Couldn't set up world generation, see the log";
		}
		if (DATA.isLoading()) {
			return "Loading world generation...";
		}
		if (data.isBusy()) {
			return "Working out structures...";
		}
		if (TERRAIN.isBusy()) {
			return "Drawing terrain...";
		}
		return null;
	}

	private void renderTooltip(GuiGraphics graphics, TextRenderer text, Palette palette, Found structure, int mouseX, int mouseY) {
		BlockPos center = structure.box().getCenter();
		String name = structure.kind().name() + (LootedStructures.contains(structure.key()) ? " (looted)" : "")
				+ (outside(structure) ? " (outside border)" : "");
		tooltip(graphics, text, palette, name, center.getX() + " / " + center.getY() + " / " + center.getZ(), mouseX, mouseY);
	}

	private void tooltip(GuiGraphics graphics, TextRenderer text, Palette palette, String name, String coords, int mouseX, int mouseY) {
		TextRenderer small = text.scaled(SMALL);
		int width = Math.max(small.width(name), small.width(coords)) + 8;
		int height = small.lineHeight() * 2 + 8;
		int x = Math.min(mouseX + 10, this.uiWidth - width - 2);
		int y = Math.min(mouseY + 10, this.uiHeight - height - 2);
		Draw.framedBox(graphics, x, y, width, height, palette.moduleBackground(), palette.accent());
		small.draw(graphics, name, x + 4, y + 4, palette.text(), false);
		small.draw(graphics, coords, x + 4, y + 4 + small.lineHeight() + 1, palette.subtext0(), false);
	}

	private Found nearestIcon(double mouseX, double mouseY) {
		Found best = null;
		double bestDistance = HIT_RADIUS * this.ui * HIT_RADIUS * this.ui;
		for (Found structure : this.shownNow) {
			BlockPos center = structure.box().getCenter();
			double dx = screenX(center.getX() + 0.5) - mouseX;
			double dy = screenY(center.getZ() + 0.5) - mouseY;
			double distance = dx * dx + dy * dy;
			if (distance <= bestDistance) {
				bestDistance = distance;
				best = structure;
			}
		}
		return best;
	}

	private void panel(GuiGraphics graphics, Palette palette, int x, int y, int width, int height) {
		Draw.roundedPanel(graphics, x, y, width, height, palette.moduleBackground(), palette.button());
	}

	private void button(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, String label, boolean primary,
			int mouseX, int mouseY, IntConsumer action) {
		boolean over = isOver(x, y, width, BOX_HEIGHT, mouseX, mouseY);
		int fill = primary ? (over ? Theme.mix(palette.accent(), 0xFFFFFFFF, 0.15F) : palette.accent()) : over ? palette.buttonHover() : palette.button();
		Draw.roundedRect(graphics, x, y, width, BOX_HEIGHT, BOX_HEIGHT / 2.0F, fill);
		int color = primary ? palette.crust() : over ? palette.accent() : palette.text();
		text.draw(graphics, label, x + (width - text.width(label)) / 2, y + (BOX_HEIGHT - text.lineHeight()) / 2 + 1, color, false);
		this.hits.add(new Hit(x, y, width, BOX_HEIGHT, action, false));
	}

	private void cycle(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, String label, String value,
			int mouseX, int mouseY, IntConsumer action) {
		text.draw(graphics, label, x, y + (BOX_HEIGHT - text.lineHeight()) / 2 + 1, palette.subtext0(), false);
		int boxX = x + width / 2;
		int boxWidth = width - width / 2;
		boolean over = isOver(boxX, y, boxWidth, BOX_HEIGHT, mouseX, mouseY);
		Draw.roundedRect(graphics, boxX, y, boxWidth, BOX_HEIGHT, BOX_HEIGHT / 2.0F, over ? palette.buttonHover() : palette.button());
		String shown = "< " + value + " >";
		text.draw(graphics, shown, boxX + (boxWidth - text.width(shown)) / 2, y + (BOX_HEIGHT - text.lineHeight()) / 2 + 1,
				over ? palette.accent() : palette.text(), false);
		this.hits.add(new Hit(boxX, y, boxWidth, BOX_HEIGHT, action, false));
	}

	private void tab(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, String label, boolean selected,
			int mouseX, int mouseY, Runnable action) {
		boolean over = isOver(x, y, width, BOX_HEIGHT, mouseX, mouseY);
		int fill = selected ? palette.accent() : over ? palette.buttonHover() : palette.button();
		Draw.roundedRect(graphics, x, y, width, BOX_HEIGHT, BOX_HEIGHT / 2.0F, fill);
		text.draw(graphics, label, x + (width - text.width(label)) / 2, y + (BOX_HEIGHT - text.lineHeight()) / 2 + 1,
				selected ? palette.crust() : over ? palette.accent() : palette.text(), false);
		this.hits.add(new Hit(x, y, width, BOX_HEIGHT, button -> action.run(), false));
	}

	private void checkbox(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, String label, boolean checked,
			int mouseX, int mouseY, Runnable action) {
		boolean over = isOver(x, y, width, ROW, mouseX, mouseY);
		drawCheck(graphics, palette, x + 1, y + 3, checked);
		text.draw(graphics, label, x + 12, y + (ROW - text.lineHeight()) / 2 + 1, over ? palette.accent() : palette.text(), false);
		this.hits.add(new Hit(x, y, width, ROW, button -> action.run(), false));
	}

	private static void drawCheck(GuiGraphics graphics, Palette palette, int x, int y, boolean checked) {
		Draw.fill(graphics, x, y, x + 8, y + 8, palette.button());
		if (checked) {
			Draw.fill(graphics, x + 2, y + 2, x + 6, y + 6, palette.accent());
		}
	}

	private static String dimensionName(ResourceKey<Level> key) {
		return key == Level.NETHER ? "Nether" : key == Level.END ? "End" : "Overworld";
	}

	private boolean overUi(double mouseX, double mouseY) {
		for (int[] blocker : this.blockers) {
			if (isOver(blocker[0], blocker[1], blocker[2], blocker[3], mouseX, mouseY)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isOver(int x, int y, int width, int height, double mouseX, double mouseY) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	private void flash(String message) {
		this.flash = message;
		this.flashAt = System.currentTimeMillis();
	}

	private void applySeed() {
		OptionalLong parsed = WorldOptions.parseSeed(seedText);
		if (parsed.isEmpty()) {
			flash("Type a seed first");
			return;
		}
		seed = parsed.getAsLong();
		this.selected = null;
		this.selectedBase = null;
		this.focus = Field.NONE;
	}

	private void saveSeed() {
		Minecraft mc = Minecraft.getInstance();
		String server = BruteSeeds.server(mc);
		if (WorldOptions.parseSeed(seedText).isEmpty()) {
			flash("Type a seed first");
			return;
		}
		if (server == null) {
			flash("Join a world first to save a seed for it");
			return;
		}
		applySeed();
		BruteSeeds.put(server, seedText.strip());
		flash("Saved for " + server + " (StructureESP and Xray (Brute) use it too)");
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double x = event.x();
		double y = event.y();
		double uiX = x / this.ui;
		double uiY = y / this.ui;
		this.pressX = uiX;
		for (int i = this.hits.size() - 1; i >= 0; i--) {
			Hit hit = this.hits.get(i);
			if (isOver(hit.x(), hit.y(), hit.width(), hit.height(), uiX, uiY)) {
				if (!hit.keepsFocus()) {
					this.focus = Field.NONE;
				}
				hit.action().accept(event.button());
				return true;
			}
		}
		this.focus = Field.NONE;
		if (overUi(uiX, uiY)) {
			return true;
		}
		if (event.button() == 0) {
			Found icon = nearestIcon(x, y);
			MapBases.Base base = nearestBase(x, y);
			if (base != null) {
				this.selectedBase = base;
				this.selected = null;
				return true;
			}
			if (icon != null) {
				this.selected = icon;
				this.selectedBase = null;
				return true;
			}
			this.dragging = true;
			this.dragMoved = false;
			this.dragDistance = 0.0;
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (this.sliding != null) {
			setSlider(this.sliding, event.x() / this.ui);
			return true;
		}
		if (this.dragging) {
			centerX -= dragX * scale;
			centerZ -= dragY * scale;
			this.dragDistance += Math.abs(dragX) + Math.abs(dragY);
			this.dragMoved |= this.dragDistance > CLICK_SLOP;
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.dragging && !this.dragMoved) {
			this.selected = null;
			this.selectedBase = null;
			plantDot(event.x(), event.y());
		}
		this.dragging = false;
		this.sliding = null;
		if (this.pendingUi != null) {
			this.module.setUiScale(this.pendingUi);
			this.pendingUi = null;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		double uiX = mouseX / this.ui;
		double uiY = mouseY / this.ui;
		if (uiX >= this.uiWidth - PAD - LIST_WIDTH && uiY >= this.listTop && uiY < this.listBottom) {
			this.listScroll = Mth.clamp(this.listScroll - (int) Math.round(scrollY * ROW * 2), 0,
					Math.max(0, this.listContent - (this.listBottom - this.listTop)));
			return true;
		}
		if (overUi(uiX, uiY)) {
			return true;
		}
		double anchorX = worldX(mouseX);
		double anchorZ = worldZ(mouseY);
		scale = Mth.clamp(scale * Math.pow(ZOOM_STEP, -scrollY), MIN_SCALE, MAX_SCALE);
		centerX = anchorX - (mouseX - this.width / 2.0) * scale;
		centerZ = anchorZ - (mouseY - this.height / 2.0) * scale;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.focus != Field.NONE) {
			boolean shortcut = (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
			String value = text(this.focus);
			switch (event.key()) {
				case GLFW.GLFW_KEY_BACKSPACE -> {
					if (shortcut) {
						setText(this.focus, "");
					} else if (!value.isEmpty()) {
						setText(this.focus, value.substring(0, value.offsetByCodePoints(value.length(), -1)));
					}
				}
				case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
					if (this.focus == Field.SEED) {
						applySeed();
					} else if (this.focus == Field.BORDER) {
						this.focus = Field.NONE;
						flash("Border set to ±" + this.module.borderRadius());
					} else {
						locate();
					}
				}
				case GLFW.GLFW_KEY_TAB -> {
					if (this.focus == Field.X) {
						this.focus = Field.Z;
					} else if (this.focus == Field.Z) {
						this.focus = Field.X;
					}
				}
				case GLFW.GLFW_KEY_ESCAPE -> this.focus = Field.NONE;
				case GLFW.GLFW_KEY_V -> {
					if (shortcut) {
						paste(Minecraft.getInstance().keyboardHandler.getClipboard());
					}
				}
				default -> {
				}
			}
			return true;
		}
		double pan = 60 * scale;
		switch (event.key()) {
			case GLFW.GLFW_KEY_LEFT -> centerX -= pan;
			case GLFW.GLFW_KEY_RIGHT -> centerX += pan;
			case GLFW.GLFW_KEY_UP -> centerZ -= pan;
			case GLFW.GLFW_KEY_DOWN -> centerZ += pan;
			default -> {
				return super.keyPressed(event);
			}
		}
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (this.focus != Field.NONE && event.isAllowedChatCharacter()) {
			type(event.codepointAsString());
			return true;
		}
		return super.charTyped(event);
	}

	private void type(String typed) {
		String clean = typed.replace("\n", "").replace("\r", "");
		if (this.focus == Field.BORDER) {
			clean = clean.replaceAll("[^0-9]", "");
		} else if (this.focus != Field.SEED) {
			clean = clean.replaceAll("[^0-9.\\-]", "");
		}
		String value = text(this.focus);
		int room = (this.focus == Field.SEED ? SEED_LENGTH : this.focus == Field.BORDER ? BORDER_LENGTH : COORD_LENGTH) - value.length();
		if (room > 0) {
			setText(this.focus, value + (clean.length() > room ? clean.substring(0, room) : clean));
		}
	}

	private void paste(String clipboard) {
		if (this.focus == Field.X || this.focus == Field.Z) {
			String[] numbers = clipboard.strip().split("[\\s,/]+");
			if (numbers.length >= 2 && parseCoord(numbers[0]) != null && parseCoord(numbers[numbers.length - 1]) != null) {
				locateX = numbers[0];
				locateZ = numbers[numbers.length - 1];
				return;
			}
		}
		type(clipboard);
	}

	private String text(Field field) {
		return switch (field) {
			case SEED -> seedText;
			case X -> locateX;
			case Z -> locateZ;
			case BORDER -> this.module.borderMode() == SeedMapViewer.BorderMode.CUSTOM ? borderText : "";
			case NONE -> "";
		};
	}

	private void setText(Field field, String value) {
		switch (field) {
			case SEED -> seedText = value;
			case X -> locateX = value;
			case Z -> locateZ = value;
			case BORDER -> {
				borderText = value;
				try {
					int radius = Integer.parseInt(value);
					if (radius > 0) {
						this.module.setBorderRadius(radius);
					}
				} catch (NumberFormatException ignored) {
				}
			}
			case NONE -> {
			}
		}
	}

	private static Double parseCoord(String value) {
		try {
			double parsed = Double.parseDouble(value.strip());
			return Double.isFinite(parsed) && Math.abs(parsed) <= 30_000_000 ? parsed : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void plantDot(double mouseX, double mouseY) {
		if (markX != null && markDimension == dimension
				&& Math.hypot(screenX(markX) - mouseX, screenY(markZ) - mouseY) <= DOT_HIT * this.ui) {
			markX = null;
			markZ = null;
			markDimension = null;
			flash("Dot cleared");
			return;
		}
		double x = Math.floor(worldX(mouseX));
		double z = Math.floor(worldZ(mouseY));
		markX = x;
		markZ = z;
		markDimension = dimension;
		locateX = coord(x);
		locateZ = coord(z);
		flash("Marked " + coord(x) + ", " + coord(z));
	}

	private void locate() {
		Double x = parseCoord(locateX);
		Double z = parseCoord(locateZ);
		if (x == null || z == null) {
			flash("Type an X and a Z first");
			return;
		}
		markX = x;
		markZ = z;
		markDimension = dimension;
		centerX = x;
		centerZ = z;
		this.focus = Field.NONE;
		flash("Marked " + coord(x) + ", " + coord(z));
	}

	private static String coord(double value) {
		return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public void removed() {
		this.module.closed();
		FraydConfig.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private enum Field {
		NONE,
		SEED,
		X,
		Z,
		BORDER
	}

	private enum Slider {
		DETAIL,
		UI_SCALE
	}

	private enum Tab {
		STRUCTURES,
		LOOTED,
		BIOMES
	}

	private record Spawn(BlockPos pos, boolean predicted) {
	}

	private record Hit(int x, int y, int width, int height, IntConsumer action, boolean keepsFocus) {
	}

	private record LootKey(ResourceKey<Level> dimension, StructureKind kind, int x, int z) {
		static LootKey parse(String key) {
			String[] parts = key.split("\\|");
			if (parts.length != 3) {
				return null;
			}
			ResourceKey<Level> dimension = switch (parts[0]) {
				case "minecraft:the_nether" -> Level.NETHER;
				case "minecraft:the_end" -> Level.END;
				case "minecraft:overworld" -> Level.OVERWORLD;
				default -> null;
			};
			Identifier id = Identifier.tryParse(parts[1]);
			StructureKind kind = id != null ? StructureKind.of(id) : null;
			String[] chunk = parts[2].split(",");
			if (dimension == null || kind == null || chunk.length != 2) {
				return null;
			}
			try {
				return new LootKey(dimension, kind, Integer.parseInt(chunk[0]) * 16 + 8, Integer.parseInt(chunk[1]) * 16 + 8);
			} catch (NumberFormatException e) {
				return null;
			}
		}
	}
}
