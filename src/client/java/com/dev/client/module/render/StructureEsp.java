package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.config.BruteSeeds;
import com.dev.client.config.LootedStructures;
import com.dev.client.config.WorldBorders.Border;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.render.ItemLocator.ListMode;
import com.dev.client.module.render.StructureWorld.Found;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.EspListSetting;
import com.dev.client.setting.EspLook;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.TextSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class StructureEsp extends Module {
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frayd Structures");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final int AREA_MARGIN = 8;
	private static final int RESCAN_CHUNKS = 2;
	private static final int RESEARCH_BLOCKS = 64;
	private static final int LOOT_MARGIN = 1;
	private static final float GOLDEN_RATIO = 0.618034F;
	private static final int PER_KIND = 3;
	private static final float[] FADES = {1.0F, 0.75F, 0.5F};
	private static final int MAX_KINDS = 6;
	private static final int BIOME_SAMPLES = 64;
	private static final int BIOME_MIN_SAMPLES = 24;
	private static final double BIOME_MATCH = 0.6;
	private static final int BIOME_DELAY_TICKS = 60;
	private static final int BIOME_RETRY_TICKS = 20;
	private static final int BIOME_RADIUS = 8;

	private final EnumSetting<ListMode> listMode = register(new EnumSetting<>("Mode", ListMode.WHITELIST));
	private final EspListSetting<StructureKind> structures = register(new EspListSetting<>("Structures", StructureKind.REGISTRY, kind -> true,
			Set.of(), 0xFFFFFF, EspLook::plain).randomColors());
	private final TextSetting seedText = register(new TextSetting("Seed", "", 64).notSaved());
	private final ButtonSetting saveSeed = register(new ButtonSetting("Save Seed", this::saveSeed));
	private final EnumSetting<StructureVersion> version = register(new EnumSetting<>("World Version", StructureVersion.AUTO));
	private final BooleanSetting biomeCheck = register(new BooleanSetting("Biome Check", true));
	private final HeaderSetting highlightHeader = register(new HeaderSetting("Highlight"));
	private final BooleanSetting highlight = register(new BooleanSetting("Highlight In Range", true));
	private final HeaderSetting finderHeader = register(new HeaderSetting("Finder"));
	private final BooleanSetting finder = register(new BooleanSetting("Find Nearest", true));
	private final NumberSetting searchRadius = register(new NumberSetting("Search Radius", 5000, 500, 30000, 500, " blocks"));
	private final BooleanSetting labels = register(new BooleanSetting("Show Labels", true));
	private final HeaderSetting arcHeader = register(new HeaderSetting("Direction Indicator"));
	private final EnumSetting<DirectionMode> directionMode = register(new EnumSetting<>("Direction Mode", DirectionMode.ARCS));
	private final NumberSetting arcDistance = register(new NumberSetting("Arc Distance", 30, 12, 150, 1, " px"));
	private final NumberSetting arcScale = register(new NumberSetting("Arc Scale", 1, 0.5, 3, 0.05, "x"));
	private final HeaderSetting lootedHeader = register(new HeaderSetting("Looted"));
	private final BooleanSetting logLooted = register(new BooleanSetting("Log Looted Structures", true));
	private final ButtonSetting clearLooted = register(new ButtonSetting("Clear Looted", this::clearLooted));

	private final AtomicInteger epoch = new AtomicInteger();
	private final Map<StructureKind, List<Found>> nearest = new ConcurrentHashMap<>();
	private final Map<String, Float> arcAngles = new HashMap<>();
	private final ServerVersionProbe probe = new ServerVersionProbe();
	private StructureVersion worldVersion;
	private boolean versionAnnounced;
	private final DirectionArcs arcs = new DirectionArcs();
	private final FlightPath flightPath = new FlightPath();
	private Long seed;
	private int seedVersion = -1;
	private ClientLevel level;
	private CompletableFuture<StructureWorld> world;
	private volatile List<Found> inRange = List.of();
	private boolean scanning;
	private ChunkPos scannedAt;
	private Set<StructureKind> scannedKinds = Set.of();
	private boolean searching;
	private BlockPos searchedAt;
	private Set<StructureKind> searchedKinds = Set.of();
	private int searchedLooted = -1;
	private int searchedRadius;
	private boolean searchedSkip;
	private Border searchedBorder;
	private volatile Border border;
	private boolean failed;
	private int biomeTicks;
	private boolean biomeChecking;
	private StructureWorld biomeChecked;
	private boolean biomeMismatch;

	public StructureEsp() {
		super("StructureESP", Category.WORLD,
				"Highlights structures near you and points to the closest ones you haven't looted, worked out from the world's seed.");
		this.structures.whitelistWhen(() -> this.listMode.get() == ListMode.WHITELIST);
		this.searchRadius.visibleWhen(this.finder::get);
		this.labels.visibleWhen(this.finder::get);
		this.directionMode.visibleWhen(this.finder::get);
		this.arcDistance.visibleWhen(this::showsArcs);
		this.arcScale.visibleWhen(this::showsArcs);
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		if (this.seed == null) {
			loadSeed(mc);
		}
		loadLooted(mc);
		if (this.seed == null && mc.player != null) {
			ToggleNotifications.info("StructureESP: type the world's seed and press Save Seed.");
		}
	}

	@Override
	protected void onDisable() {
		resetWorld();
	}

	public void onJoin(Minecraft mc) {
		this.seed = null;
		this.seedText.set("");
		resetWorld();
		loadSeed(mc);
		loadLooted(mc);
		this.probe.reset();
		this.versionAnnounced = false;
		this.worldVersion = null;
	}

	private void resetWorld() {
		this.epoch.incrementAndGet();
		this.world = null;
		this.level = null;
		this.inRange = List.of();
		this.nearest.clear();
		this.arcAngles.clear();
		this.flightPath.clear();
		this.scanning = false;
		this.searching = false;
		this.scannedAt = null;
		this.searchedAt = null;
		this.failed = false;
		this.biomeTicks = 0;
		this.biomeChecking = false;
		this.biomeChecked = null;
		this.biomeMismatch = false;
	}

	private void loadSeed(Minecraft mc) {
		String server = BruteSeeds.server(mc);
		if (server == null) {
			return;
		}
		this.seedVersion = BruteSeeds.version();
		String saved = BruteSeeds.get(server);
		if (saved == null) {
			IntegratedServer local = mc.getSingleplayerServer();
			if (local != null) {
				saved = Long.toString(local.getWorldData().worldGenOptions().seed());
			}
		}
		if (saved != null) {
			this.seedText.set(saved);
			OptionalLong parsed = WorldOptions.parseSeed(saved);
			this.seed = parsed.isPresent() ? parsed.getAsLong() : null;
		}
	}

	private void loadLooted(Minecraft mc) {
		String server = BruteSeeds.server(mc);
		if (server != null) {
			LootedStructures.ensure(server);
		}
	}


	private void syncSeed(Minecraft mc) {
		if (BruteSeeds.version() == this.seedVersion) {
			return;
		}
		this.seedVersion = BruteSeeds.version();
		String server = BruteSeeds.server(mc);
		String saved = server != null ? BruteSeeds.get(server) : null;
		if (saved == null || saved.equals(this.seedText.get().strip())) {
			return;
		}
		this.seedText.set(saved);
		OptionalLong parsed = WorldOptions.parseSeed(saved);
		this.seed = parsed.isPresent() ? parsed.getAsLong() : null;
		resetWorld();
	}

	private void saveSeed() {
		Minecraft mc = Minecraft.getInstance();
		OptionalLong parsed = WorldOptions.parseSeed(this.seedText.get());
		if (parsed.isEmpty()) {
			ToggleNotifications.info("StructureESP: type the world's seed first.");
			return;
		}
		String server = BruteSeeds.server(mc);
		if (server != null) {
			BruteSeeds.put(server, this.seedText.get().strip());
			this.seedVersion = BruteSeeds.version();
		}
		this.seed = parsed.getAsLong();
		resetWorld();
		ToggleNotifications.info("StructureESP: seed saved" + (server != null ? " for " + server + " (Xray (Brute) uses it too)" : "")
				+ ", working out structures...");
	}

	private void clearLooted() {
		int count = LootedStructures.clear();
		ToggleNotifications.info("StructureESP: cleared " + count + " looted structure" + (count == 1 ? "" : "s") + " for this server.");
	}

	public void tick(Minecraft mc) {
		syncSeed(mc);
		if (!isEnabled() || mc.level == null || mc.player == null || this.seed == null) {
			return;
		}
		loadLooted(mc);
		this.border = MapBorder.current(mc, mc.level.dimension());
		StructureVersion version = resolveVersion(mc);
		if (version == null) {
			if (this.world != null) {
				resetWorld();
			}
			return;
		}
		if (mc.level != this.level || this.world == null || version != this.worldVersion) {
			resetWorld();
			this.level = mc.level;
			this.worldVersion = version;
			startWorld(mc.level, this.seed, version);
		}
		StructureWorld world = readyWorld();
		if (world == null) {
			return;
		}
		checkBiomes(mc, world);
		if (this.biomeMismatch && this.biomeCheck.get()) {
			this.inRange = List.of();
			this.nearest.clear();
			this.flightPath.clear();
			this.scannedAt = null;
			this.searchedAt = null;
			return;
		}
		Set<StructureKind> wanted = wanted();
		if (this.highlight.get()) {
			scan(mc, world, wanted);
		} else {
			this.inRange = List.of();
		}
		if (this.finder.get()) {
			search(mc, world, wanted);
		} else {
			this.nearest.clear();
		}
		if (this.logLooted.get()) {
			checkLooted(mc);
		}
		if (showsFlightPath()) {
			this.flightPath.tick(mc.level, mc.player.getEyePosition(), paths(mc));
		} else {
			this.flightPath.clear();
		}
	}

	private boolean showsArcs() {
		return this.finder.get() && this.directionMode.get() == DirectionMode.ARCS;
	}

	private boolean showsFlightPath() {
		return this.finder.get() && this.directionMode.get() == DirectionMode.FLIGHT_PATH;
	}

	private List<FlightPath.Path> paths(Minecraft mc) {
		Vec3 eyes = mc.player.getEyePosition();
		Set<StructureKind> kinds = shownKinds(eyes, mc.level.dimension());
		List<FlightPath.Path> paths = new ArrayList<>();
		for (Map.Entry<StructureKind, List<Found>> entry : this.nearest.entrySet()) {
			if (!kinds.contains(entry.getKey())) {
				continue;
			}
			List<Found> ranked = ranked(entry.getValue(), eyes, mc.level.dimension());
			for (int i = 0; i < ranked.size(); i++) {
				Found found = ranked.get(i);
				String label = null;
				if (i == 0 && this.labels.get()) {
					label = entry.getKey().name() + " " + Math.round(Math.sqrt(distanceSq(found, eyes))) + "m";
				}
				paths.add(new FlightPath.Path(found.key(), found.box(), rgb(entry.getKey()), FADES[i], label));
			}
		}
		return paths;
	}

	private List<Found> ranked(List<Found> list, Vec3 from, ResourceKey<Level> dimension) {
		List<Found> ranked = new ArrayList<>();
		for (Found found : list) {
			if (!hidden(found) && found.dimension() == dimension) {
				ranked.add(found);
			}
		}
		ranked.sort(Comparator.comparingDouble(found -> distanceSq(found, from)));
		return ranked.size() > PER_KIND ? ranked.subList(0, PER_KIND) : ranked;
	}

	private Set<StructureKind> shownKinds(Vec3 from, ResourceKey<Level> dimension) {
		Map<StructureKind, Double> closest = new HashMap<>();
		if (this.finder.get()) {
			for (List<Found> list : this.nearest.values()) {
				for (Found found : list) {
					if (!hidden(found) && found.dimension() == dimension) {
						closest.merge(found.kind(), distanceSq(found, from), Math::min);
					}
				}
			}
		}
		if (this.highlight.get()) {
			Set<StructureKind> scanned = this.scannedKinds;
			for (Found found : this.inRange) {
				if (scanned.contains(found.kind()) && !hidden(found) && found.dimension() == dimension) {
					closest.merge(found.kind(), distanceSq(found, from), Math::min);
				}
			}
		}
		if (closest.size() <= MAX_KINDS) {
			return closest.keySet();
		}
		List<Map.Entry<StructureKind, Double>> sorted = new ArrayList<>(closest.entrySet());
		sorted.sort(Map.Entry.comparingByValue());
		Set<StructureKind> kinds = new HashSet<>();
		for (int i = 0; i < MAX_KINDS; i++) {
			kinds.add(sorted.get(i).getKey());
		}
		return kinds;
	}

	private StructureVersion resolveVersion(Minecraft mc) {
		if (this.version.get() != StructureVersion.AUTO) {
			return this.version.get();
		}
		this.probe.tick(mc);
		if (!this.probe.isDone()) {
			return null;
		}
		StructureVersion.Detection detection = this.probe.result();
		StructureVersion detected = detection == null ? StructureVersion.V1_21 : detection.version();
		if (!this.versionAnnounced) {
			this.versionAnnounced = true;
			if (detection == null) {
				ToggleNotifications.info("StructureESP: couldn't tell this server's version, assuming 1.21+. Set World Version if its world is older.");
			} else if (detected == null) {
				ToggleNotifications.info("StructureESP: this server reports " + detection.source()
						+ ", and structures can only be worked out for worlds generated on 1.18 or newer. Set World Version to override.");
			} else if (detected != StructureVersion.V1_21) {
				ToggleNotifications.info("StructureESP: this server reports " + detection.source() + ", using " + detected + " structures.");
			}
		}
		return detected;
	}

	private void startWorld(ClientLevel level, long seed, StructureVersion version) {
		int myEpoch = this.epoch.get();
		LevelHeightAccessor heights = LevelHeightAccessor.create(level.getMinY(), level.getHeight());
		this.world = StructureData.get(EXECUTOR).thenApplyAsync(data -> StructureWorld.create(data, seed, level.dimension(), heights, version), EXECUTOR);
		this.world.whenComplete((world, error) -> {
			if (error != null) {
				Minecraft.getInstance().execute(() -> {
					if (this.epoch.get() == myEpoch && !this.failed) {
						this.failed = true;
						ToggleNotifications.info("StructureESP: couldn't set up world generation, see the log.");
					}
				});
			}
		});
	}

	private void checkBiomes(Minecraft mc, StructureWorld world) {
		if (this.biomeChecked == world || this.biomeChecking || ++this.biomeTicks < BIOME_DELAY_TICKS) {
			return;
		}
		ClientLevel level = mc.level;
		ChunkPos center = mc.player.chunkPosition();
		RandomSource random = RandomSource.create();
		int radius = Math.min(BIOME_RADIUS, mc.options.getEffectiveRenderDistance());
		int minQuartY = QuartPos.fromBlock(level.getMinY());
		int maxQuartY = QuartPos.fromBlock(level.getMaxY());
		int playerQuartY = QuartPos.fromBlock(mc.player.getBlockY());
		List<int[]> spots = new ArrayList<>();
		List<ResourceKey<Biome>> actual = new ArrayList<>();
		for (int i = 0; i < BIOME_SAMPLES * 4 && spots.size() < BIOME_SAMPLES; i++) {
			int chunkX = center.x + random.nextInt(radius * 2 + 1) - radius;
			int chunkZ = center.z + random.nextInt(radius * 2 + 1) - radius;
			if (!level.hasChunk(chunkX, chunkZ)) {
				continue;
			}
			int quartX = (chunkX << 2) + random.nextInt(4);
			int quartZ = (chunkZ << 2) + random.nextInt(4);
			int quartY = Mth.clamp(playerQuartY + random.nextInt(9) - 4, minQuartY, maxQuartY);
			Optional<ResourceKey<Biome>> key = level.getNoiseBiome(quartX, quartY, quartZ).unwrapKey();
			if (key.isPresent()) {
				spots.add(new int[] {quartX, quartY, quartZ});
				actual.add(key.get());
			}
		}
		if (spots.size() < BIOME_MIN_SAMPLES) {
			this.biomeTicks = BIOME_DELAY_TICKS - BIOME_RETRY_TICKS;
			return;
		}
		this.biomeChecking = true;
		int myEpoch = this.epoch.get();
		ResourceKey<Level> dimension = level.dimension();
		CompletableFuture.supplyAsync(() -> {
			int matches = 0;
			for (int i = 0; i < spots.size(); i++) {
				int[] spot = spots.get(i);
				if (world.predictedBiome(spot[0], spot[1], spot[2]).filter(actual.get(i)::equals).isPresent()) {
					matches++;
				}
			}
			return matches / (double) spots.size();
		}, EXECUTOR).whenComplete((match, error) -> Minecraft.getInstance().execute(() -> {
			if (this.epoch.get() != myEpoch) {
				return;
			}
			this.biomeChecking = false;
			this.biomeChecked = world;
			if (error != null) {
				Frayd.LOGGER.warn("StructureESP: biome check failed", error);
				return;
			}
			this.biomeMismatch = match < BIOME_MATCH;
			if (this.biomeMismatch) {
				String name = dimensionName(dimension);
				ToggleNotifications.info("StructureESP: only " + Math.round(match * 100) + "% of the " + name
						+ "'s biomes around you match this seed, so its structures would be wrong here. This server's " + name
						+ " was probably generated from a different seed (a reset " + name + " or a separate world). "
						+ (this.biomeCheck.get() ? "Hiding " + name + " structures; turn off Biome Check to show them anyway." : "Biome Check is off, so they're still shown."));
			}
		}));
	}

	private static String dimensionName(ResourceKey<Level> dimension) {
		return dimension == Level.NETHER ? "Nether" : dimension == Level.END ? "End" : "Overworld";
	}

	private StructureWorld readyWorld() {
		if (this.world == null || !this.world.isDone() || this.world.isCompletedExceptionally()) {
			return null;
		}
		return this.world.join();
	}

	private Set<StructureKind> wanted() {
		Set<StructureKind> active = this.structures.active();
		boolean whitelist = this.listMode.get() == ListMode.WHITELIST;
		Set<StructureKind> wanted = new HashSet<>();
		for (StructureKind kind : StructureKind.REGISTRY) {
			if (active.contains(kind) == whitelist && (this.worldVersion == null || !this.worldVersion.hides(kind))) {
				wanted.add(kind);
			}
		}
		return Set.copyOf(wanted);
	}

	private void scan(Minecraft mc, StructureWorld world, Set<StructureKind> wanted) {
		ChunkPos center = mc.player.chunkPosition();
		boolean moved = this.scannedAt == null || Math.max(Math.abs(center.x - this.scannedAt.x), Math.abs(center.z - this.scannedAt.z)) >= RESCAN_CHUNKS;
		if (this.scanning || !moved && wanted.equals(this.scannedKinds)) {
			return;
		}
		this.scanning = true;
		this.scannedAt = center;
		this.scannedKinds = wanted;
		int radius = mc.options.getEffectiveRenderDistance() + AREA_MARGIN;
		int myEpoch = this.epoch.get();
		CompletableFuture.supplyAsync(() -> world.inArea(wanted, center.x - radius, center.z - radius, center.x + radius, center.z + radius,
				() -> this.epoch.get() != myEpoch), EXECUTOR).whenComplete((found, error) -> Minecraft.getInstance().execute(() -> {
			if (error != null) {
				Frayd.LOGGER.warn("StructureESP: structure scan failed", error);
			}
			if (this.epoch.get() != myEpoch) {
				return;
			}
			this.scanning = false;
			if (found != null) {
				this.inRange = List.copyOf(found);
			}
		}));
	}

	private void search(Minecraft mc, StructureWorld world, Set<StructureKind> wanted) {
		BlockPos at = mc.player.blockPosition();
		int radius = this.searchRadius.get().intValue();
		boolean moved = this.searchedAt == null || Math.abs(at.getX() - this.searchedAt.getX()) > RESEARCH_BLOCKS
				|| Math.abs(at.getZ() - this.searchedAt.getZ()) > RESEARCH_BLOCKS;
		Border border = this.border;
		boolean changed = !wanted.equals(this.searchedKinds) || this.searchedLooted != LootedStructures.version() || this.searchedRadius != radius
				|| this.searchedSkip != this.logLooted.get() || !Objects.equals(border, this.searchedBorder);
		if (this.searching || !moved && !changed) {
			return;
		}
		this.searching = true;
		this.searchedAt = at;
		this.searchedKinds = wanted;
		this.searchedLooted = LootedStructures.version();
		this.searchedRadius = radius;
		this.searchedSkip = this.logLooted.get();
		this.searchedBorder = border;
		this.nearest.keySet().retainAll(wanted);
		boolean skipLooted = this.logLooted.get();
		int myEpoch = this.epoch.get();
		int chunkX = at.getX() >> 4;
		int chunkZ = at.getZ() >> 4;
		int radiusChunks = Math.max(1, radius >> 4);
		CompletableFuture.runAsync(() -> {
			for (StructureKind kind : wanted) {
				if (this.epoch.get() != myEpoch) {
					return;
				}
				List<Found> found = world.nearest(kind, chunkX, chunkZ, radiusChunks, PER_KIND,
						start -> skipLooted && LootedStructures.contains(start.key()) || outside(start, border), () -> this.epoch.get() != myEpoch);
				if (this.epoch.get() != myEpoch) {
					return;
				}
				if (found.isEmpty()) {
					this.nearest.remove(kind);
				} else {
					this.nearest.put(kind, List.copyOf(found));
				}
			}
		}, EXECUTOR).whenComplete((ignored, error) -> Minecraft.getInstance().execute(() -> {
			if (error != null) {
				Frayd.LOGGER.warn("StructureESP: structure search failed", error);
			}
			if (this.epoch.get() == myEpoch) {
				this.searching = false;
			}
		}));
	}

	private void checkLooted(Minecraft mc) {
		BlockPos pos = mc.player.blockPosition();
		for (Found found : this.inRange) {
			markIfInside(found, pos);
		}
		for (List<Found> list : List.copyOf(this.nearest.values())) {
			for (Found found : list) {
				markIfInside(found, pos);
			}
		}
	}

	private void markIfInside(Found found, BlockPos pos) {
		if (!found.box().inflatedBy(LOOT_MARGIN).isInside(pos) || !LootedStructures.add(found.key())) {
			return;
		}
		BlockPos center = found.box().getCenter();
		ToggleNotifications.info("StructureESP: " + found.kind().name() + " at " + center.getX() + " / " + center.getY() + " / " + center.getZ()
				+ " marked looted, it won't be shown again.");
	}

	private boolean hidden(Found found) {
		return this.logLooted.get() && LootedStructures.contains(found.key()) || outside(found, this.border);
	}

	private static boolean outside(Found found, Border border) {
		if (border == null) {
			return false;
		}
		BlockPos center = found.box().getCenter();
		return !border.contains(center.getX() + 0.5, center.getZ() + 0.5);
	}

	public BlockPos nearestTarget(Vec3 from, ResourceKey<Level> dimension) {
		if (!isEnabled() || !this.finder.get()) {
			return null;
		}
		Found best = null;
		double bestDistance = Double.MAX_VALUE;
		for (List<Found> list : this.nearest.values()) {
			for (Found found : list) {
				if (hidden(found) || found.dimension() != dimension) {
					continue;
				}
				double distance = distanceSq(found, from);
				if (distance < bestDistance) {
					bestDistance = distance;
					best = found;
				}
			}
		}
		return best == null ? null : best.box().getCenter();
	}

	StructureVersion resolvedVersion() {
		return this.worldVersion;
	}

	EspLook look(StructureKind kind) {
		return this.listMode.get() == ListMode.WHITELIST ? this.structures.look(kind) : this.structures.defaultLook();
	}

	int rgb(StructureKind kind) {
		if (this.listMode.get() == ListMode.WHITELIST) {
			return this.structures.look(kind).rgb();
		}
		float hue = (kind.index() * GOLDEN_RATIO) % 1.0F;
		return Mth.hsvToRgb(hue, 0.8F, 1.0F);
	}

	private static int recolor(int argb, int rgb, float fade) {
		int alpha = Math.round((argb >>> 24) * fade);
		return alpha << 24 | rgb & 0xFFFFFF;
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null || mc.level != this.level) {
			return;
		}
		if (showsFlightPath()) {
			this.flightPath.render(mc.gameRenderer.getMainCamera().position(), mc.gameRenderer.getMainCamera().rotation());
		}
		List<Found> found = this.inRange;
		if (!this.highlight.get() || found.isEmpty()) {
			return;
		}
		Vec3 player = mc.player.position();
		Set<StructureKind> wanted = this.scannedKinds;
		Set<StructureKind> kinds = shownKinds(player, mc.level.dimension());
		Map<StructureKind, List<Found>> byKind = new HashMap<>();
		for (Found structure : found) {
			if (wanted.contains(structure.kind()) && kinds.contains(structure.kind()) && !hidden(structure)) {
				byKind.computeIfAbsent(structure.kind(), kind -> new ArrayList<>()).add(structure);
			}
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		MultiBufferSource buffers = WorldBuffers.get();
		VertexConsumer quads = buffers.getBuffer(WorldRenderTypes.BLOCK_QUADS);
		VertexConsumer lines = buffers.getBuffer(WorldRenderTypes.BLOCK_LINES);
		VertexConsumer tracers = buffers.getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		TracerStart start = null;
		for (Map.Entry<StructureKind, List<Found>> entry : byKind.entrySet()) {
			List<Found> list = entry.getValue();
			list.sort(Comparator.comparingDouble(structure -> distanceSq(structure, player)));
			EspLook look = look(entry.getKey());
			int rgb = rgb(entry.getKey());
			for (int i = 0; i < Math.min(PER_KIND, list.size()); i++) {
				float fade = FADES[i];
				BoundingBox box = list.get(i).box();
				AABB aabb = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
				if (look.fill()) {
					WorldLines.filledBox(quads, pose, camera, aabb, recolor(look.fillColor(), rgb, fade));
				}
				if (look.outline()) {
					WorldLines.box(lines, pose, camera, aabb, recolor(look.lineColor(), rgb, fade), look.lineWidth());
				}
				if (look.tracer()) {
					if (start == null) {
						start = TracerStart.of(mc, false);
					}
					start.line(tracers, aabb.getCenter(), recolor(look.tracerColor(), rgb, fade), look.tracerWidth());
				}
			}
		}
	}

	private static double distanceSq(Found structure, Vec3 from) {
		BlockPos center = structure.box().getCenter();
		double dx = center.getX() + 0.5 - from.x;
		double dz = center.getZ() + 0.5 - from.z;
		return dx * dx + dz * dz;
	}

	public void renderHud(GuiGraphics graphics, Minecraft mc) {
		if (!isEnabled() || !this.finder.get() || mc.player == null || mc.level != this.level || this.nearest.isEmpty()) {
			this.arcAngles.clear();
			return;
		}
		if (showsFlightPath()) {
			this.arcAngles.clear();
			if (this.labels.get()) {
				this.flightPath.renderLabels(graphics);
			}
			return;
		}
		Vec3 eyes = mc.gameRenderer.getMainCamera().position();
		float cameraYaw = mc.gameRenderer.getMainCamera().yRot();
		Set<StructureKind> kinds = shownKinds(eyes, mc.level.dimension());
		this.arcs.begin(graphics, this.arcDistance.get().floatValue(), this.arcScale.get().floatValue());
		Set<String> drawn = new HashSet<>();
		for (Map.Entry<StructureKind, List<Found>> entry : this.nearest.entrySet()) {
			if (!kinds.contains(entry.getKey())) {
				continue;
			}
			int shownCount = 0;
			for (Found found : ranked(entry.getValue(), eyes, mc.level.dimension())) {
				BlockPos center = found.box().getCenter();
				double dx = center.getX() + 0.5 - eyes.x;
				double dz = center.getZ() + 0.5 - eyes.z;
				float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
				float angle = Mth.wrapDegrees(targetYaw - cameraYaw);
				Float shown = this.arcAngles.get(found.key());
				float eased = shown == null ? angle : shown + Mth.wrapDegrees(angle - shown) * this.arcs.easing();
				this.arcAngles.put(found.key(), eased);
				drawn.add(found.key());
				String label = this.labels.get() && shownCount == 0
						? entry.getKey().name() + " " + Math.round(Math.sqrt(dx * dx + dz * dz)) + "m" : null;
				this.arcs.draw(eased, rgb(entry.getKey()), FADES[shownCount], label);
				shownCount++;
			}
		}
		this.arcAngles.keySet().retainAll(drawn);
		this.arcs.end();
	}

	public enum DirectionMode {
		ARCS("Arcs"),
		FLIGHT_PATH("Flight Path");

		private final String label;

		DirectionMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
