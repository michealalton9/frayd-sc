package com.dev.client.module.render;

import com.dev.client.config.BruteSeeds;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.TextSetting;
import com.dev.client.text.TextRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

public class PlayerDiEsti extends Module {
	private static final long BLOCK_RESCAN_MILLIS = 2_000L;
	private static final int ESTIMATE_TICKS = 20;
	private static final int ITEM_TICKS = 20;
	private static final int MEMORY_CHUNKS = 64;
	private static final int FALLBACK_SIM = 10;
	private static final int TRACER_PIECES = 24;
	private static final float TRACER_WIDTH = 2.5F;
	private static final float TRAIL_WIDTH = 2.0F;
	private static final float LABEL_SCALE = 0.7F;
	private static final int ANNOUNCE_CHUNKS = 4;
	private static final double ANNOUNCE_DEGREES = 35.0;
	private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Search Mode", Mode.CLEAN_SEARCH));
	private final HeaderSetting compareHeader = register(new HeaderSetting("Compare"));
	private final TextSetting seedText = register(new TextSetting("Seed", "", 64).notSaved());
	private final ButtonSetting saveSeed = register(new ButtonSetting("Save Seed", this::saveSeed));
	private final HeaderSetting estimateHeader = register(new HeaderSetting("Estimation"));
	private final NumberSetting simDistance = register(new NumberSetting("Sim Distance", 0, 0, 32, 1, ""));
	private final NumberSetting minEvidence = register(new NumberSetting("Min Evidence", 4, 1, 30, 1, ""));
	private final NumberSetting maxDirections = register(new NumberSetting("Max Directions", 4, 1, 8, 1, ""));
	private final BooleanSetting ignoreOwn = register(new BooleanSetting("Ignore Own Trail", true));
	private final ButtonSetting rescan = register(new ButtonSetting("Clear And Rescan", this::clearAndRescan));
	private final HeaderSetting displayHeader = register(new HeaderSetting("Display"));
	private final NumberSetting skyHeight = register(new NumberSetting("Sky Height", 220, 64, 320, 4, ""));
	private final NumberSetting tracerLength = register(new NumberSetting("Tracer Length", 1500, 100, 5000, 50, " blocks"));
	private final BooleanSetting showTrail = register(new BooleanSetting("Show Trail", true));
	private final BooleanSetting showEvidence = register(new BooleanSetting("Show Evidence", false));
	private final BooleanSetting labels = register(new BooleanSetting("Show Labels", true));
	private final NumberSetting labelTransparency = register(new NumberSetting("Label Transparency", 100, 0, 100, 5, "%"));
	private final BooleanSetting chatAlerts = register(new BooleanSetting("Chat Alerts", true));
	private final ColorSetting tracerColor = register(new ColorSetting("Tracer Color", 0xFF55DDFF));
	private final ColorSetting trailColor = register(new ColorSetting("Trail Color", 0xFF3399CC));
	private final ColorSetting evidenceColor = register(new ColorSetting("Evidence Color", 0xFFFFAA33));

	private final BaseScanner scanner = new BaseScanner();
	private final TrailCompare compare = new TrailCompare();
	private final Long2ObjectOpenHashMap<TrailMap.Evidence> evidence = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<double[]> firstPresence = new Long2ObjectOpenHashMap<>();
	private final LongOpenHashSet ticked = new LongOpenHashSet();
	private final Long2IntOpenHashMap items = new Long2IntOpenHashMap();
	private final List<TrailMap.Exit> announced = new ArrayList<>();
	private List<TrailMap.Path> paths = List.of();
	private List<TrailMap.Exit> exits = List.of();
	private ClientLevel level;
	private Mode scannedMode;
	private ChunkPos tickedAt;
	private ChunkPos estimatedAt;
	private boolean dirty;
	private int ticks;
	private Long seed;
	private int seedVersion = -1;
	private String status;

	public PlayerDiEsti() {
		super("PlayerDi Esti", Category.WORLD, "Estimates which way a player or group went from what they left behind: chunks they touched (cut trees, "
				+ "digging, building, paths, dropped items) and chunks that were ticked near them (grown kelp and plants), sized by the server's "
				+ "simulation distance. Draws the trail and sky tracers out along each likely direction, splitting where a group split. Compare "
				+ "checks the terrain against the seed for much more evidence.");
		this.compareHeader.visibleWhen(this::isCompare);
		this.seedText.visibleWhen(this::isCompare);
		this.saveSeed.visibleWhen(this::isCompare);
		this.simDistance.displayAs(value -> value <= 0.0 ? "Auto" : (int) value + " chunks");
		this.skyHeight.displayAs(value -> "Y " + (int) value);
		this.labelTransparency.visibleWhen(this.labels::get);
	}

	public List<Direction> directions() {
		List<Direction> out = new ArrayList<>(this.exits.size());
		for (TrailMap.Exit exit : this.exits) {
			out.add(new Direction(exit.chunkX() * 16 + 8, exit.chunkZ() * 16 + 8, exit.dirX(), exit.dirZ(), exit.strength()));
		}
		return out;
	}

	private boolean isCompare() {
		return this.mode.get() == Mode.COMPARE;
	}

	@Override
	protected void onEnable() {
		Minecraft mc = Minecraft.getInstance();
		if (this.seed == null) {
			loadSeed(mc);
		}
		resetLevel();
	}

	@Override
	protected void onDisable() {
		resetLevel();
	}

	public void onJoin(Minecraft mc) {
		this.seed = null;
		this.seedText.set("");
		loadSeed(mc);
		resetLevel();
	}

	private void resetLevel() {
		this.scanner.reset();
		this.compare.reset();
		this.evidence.clear();
		this.firstPresence.clear();
		this.ticked.clear();
		this.items.clear();
		this.announced.clear();
		this.paths = List.of();
		this.exits = List.of();
		this.level = null;
		this.tickedAt = null;
		this.estimatedAt = null;
		this.status = null;
	}

	private void clearAndRescan() {
		resetLevel();
		ToggleNotifications.info("PlayerDi Esti: cleared, scanning again.");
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
		this.compare.reset();
	}

	private void saveSeed() {
		Minecraft mc = Minecraft.getInstance();
		OptionalLong parsed = WorldOptions.parseSeed(this.seedText.get());
		if (parsed.isEmpty()) {
			ToggleNotifications.info("PlayerDi Esti: type the world's seed first.");
			return;
		}
		String server = BruteSeeds.server(mc);
		if (server != null) {
			BruteSeeds.put(server, this.seedText.get().strip());
			this.seedVersion = BruteSeeds.version();
		}
		this.seed = parsed.getAsLong();
		this.compare.reset();
		ToggleNotifications.info("PlayerDi Esti: seed saved" + (server != null ? " for " + server + " (StructureESP, BaseFinder and Xray (Brute) use it too)" : "")
				+ ", comparing terrain against it...");
	}

	private int simRadius(Minecraft mc) {
		int chosen = (int) Math.round(this.simDistance.get());
		if (chosen > 0) {
			return chosen;
		}
		int server = mc.level.getServerSimulationDistance();
		return server > 0 ? server : FALLBACK_SIM;
	}

	public void tick(Minecraft mc) {
		syncSeed(mc);
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		if (mc.level != this.level || this.mode.get() != this.scannedMode) {
			resetLevel();
			this.level = mc.level;
			this.scannedMode = this.mode.get();
		}
		int radius = mc.options.getEffectiveRenderDistance();
		int sim = simRadius(mc);
		ChunkPos center = mc.player.chunkPosition();
		trackTicked(center, sim);
		this.scanner.tick(mc.level, mc.player.position(), radius, new BaseScanner.Options(false, false, false, true), report -> refresh(report.key));
		if (isCompare()) {
			if (this.seed == null) {
				this.status = "type the world's seed and press Save Seed";
			} else {
				this.compare.tick(mc, this.seed, structureVersion(), this.scanner.reports().keySet(), radius, this::refresh);
				this.status = this.compare.status();
			}
		} else {
			this.status = null;
		}
		if (++this.ticks % ITEM_TICKS == 0) {
			countItems(mc);
		}
		if (this.ticks % ESTIMATE_TICKS == 0 && (this.dirty || !center.equals(this.estimatedAt))) {
			estimate(center, radius, sim);
		}
	}

	private StructureVersion structureVersion() {
		StructureVersion version = ModuleManager.get(StructureEsp.class).resolvedVersion();
		return version != null ? version : StructureVersion.V1_21;
	}

	private void trackTicked(ChunkPos center, int sim) {
		if (center.equals(this.tickedAt)) {
			return;
		}
		this.tickedAt = center;
		for (int dx = -sim; dx <= sim; dx++) {
			for (int dz = -sim; dz <= sim; dz++) {
				this.ticked.add(ChunkPos.asLong(center.x + dx, center.z + dz));
			}
		}
	}

	private void countItems(Minecraft mc) {
		Long2IntOpenHashMap now = new Long2IntOpenHashMap();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof ItemEntity) {
				now.addTo(ChunkPos.asLong(SectionPos.blockToSectionCoord(entity.getBlockX()), SectionPos.blockToSectionCoord(entity.getBlockZ())), 1);
			}
		}
		LongOpenHashSet changed = new LongOpenHashSet();
		for (long key : now.keySet()) {
			if (this.items.get(key) != now.get(key)) {
				changed.add(key);
			}
		}
		for (long key : this.items.keySet()) {
			if (!now.containsKey(key)) {
				changed.add(key);
			}
		}
		this.items.clear();
		this.items.putAll(now);
		for (long key : changed) {
			refresh(key);
		}
	}

	private void refresh(long key) {
		BaseScanner.Report report = this.scanner.report(key);
		if (report == null) {
			return;
		}
		Set<BaseSignals.Structure> nearby = EnumSet.noneOf(BaseSignals.Structure.class);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				BaseScanner.Report next = this.scanner.report(ChunkPos.asLong(report.chunkX + dx, report.chunkZ + dz));
				if (next != null) {
					nearby.addAll(next.signatures);
				}
			}
		}
		BaseScore.Verdict verdict = BaseScore.judge(report, nearby, new BaseScore.Options(false, false), null, 0);
		double contact = Math.min(12.0, verdict.score()) + Math.min(4.0, report.decayingLeaves * 0.1);
		double presence;
		double opportunities;
		int y = verdict.y();
		TrailCompare.Result seeded = isCompare() && !this.compare.unsupported() ? this.compare.result(key) : null;
		if (seeded != null) {
			contact += Math.min(8.0, seeded.cutLogs() * 0.4) + Math.min(6.0, seeded.dug() * 0.08) + Math.min(8.0, seeded.placed() * 0.15)
					+ Math.min(6.0, seeded.paths() * 0.5) + Math.min(4.0, seeded.harvested() * 0.3);
			presence = Math.min(10.0, seeded.grown() * 0.5) + (seeded.cutLogs() > 0 && seeded.leavesGone() > 10 ? 2.0 : 0.0);
			opportunities = seeded.ungrown();
			if (seeded.y() != Integer.MIN_VALUE) {
				y = seeded.y();
			}
		} else {
			presence = Math.min(6.0, report.kelpGrown * 0.5) + (geodeGrown(report) ? 2.0 : 0.0);
			opportunities = report.kelpNatural;
		}
		presence += Math.min(2.0, this.items.get(key) * 0.3);
		if (this.ignoreOwn.get() && this.ticked.contains(key)) {
			double[] first = this.firstPresence.get(key);
			presence = first != null ? first[0] : 0.0;
			opportunities = first != null ? first[1] : 0.0;
		} else {
			this.firstPresence.put(key, new double[]{presence, opportunities});
		}
		if (contact <= 0.0 && presence <= 0.0 && opportunities <= 0.0) {
			if (this.evidence.remove(key) != null) {
				this.dirty = true;
			}
			return;
		}
		this.evidence.put(key, new TrailMap.Evidence(report.chunkX, report.chunkZ, presence, opportunities, contact, y));
		this.dirty = true;
	}

	private static boolean geodeGrown(BaseScanner.Report report) {
		int total = report.buds + report.clusters;
		return total >= 12 && report.clusters >= total * 0.55;
	}

	private void estimate(ChunkPos center, int radius, int sim) {
		this.dirty = false;
		this.estimatedAt = center;
		this.evidence.long2ObjectEntrySet().removeIf(entry -> Math.max(Math.abs(entry.getValue().chunkX() - center.x),
				Math.abs(entry.getValue().chunkZ() - center.z)) > MEMORY_CHUNKS);
		this.paths = TrailMap.estimate(this.evidence, center.x, center.z, radius, sim, this.minEvidence.get());
		List<TrailMap.Exit> all = new ArrayList<>();
		for (TrailMap.Path path : this.paths) {
			all.addAll(path.exits());
		}
		all.sort(Comparator.comparingDouble(TrailMap.Exit::strength).reversed());
		this.exits = List.copyOf(all.subList(0, Math.min(all.size(), (int) Math.round(this.maxDirections.get()))));
		if (this.chatAlerts.get()) {
			for (TrailMap.Exit exit : this.exits) {
				announce(exit);
			}
		}
	}

	private void announce(TrailMap.Exit exit) {
		for (TrailMap.Exit old : this.announced) {
			boolean near = Math.max(Math.abs(old.chunkX() - exit.chunkX()), Math.abs(old.chunkZ() - exit.chunkZ())) <= ANNOUNCE_CHUNKS;
			double turn = Math.abs(((old.bearing() - exit.bearing()) % 360.0 + 540.0) % 360.0 - 180.0);
			if (near && turn <= ANNOUNCE_DEGREES) {
				return;
			}
		}
		this.announced.add(exit);
		int bearing = (int) Math.round(exit.bearing()) % 360;
		ToggleNotifications.info("PlayerDi Esti: a trail leaves toward " + compass(exit.bearing()) + " (" + bearing + "°) from "
				+ (exit.chunkX() * 16 + 8) + " / " + (exit.chunkZ() * 16 + 8) + ".");
	}

	private static String compass(double bearing) {
		return COMPASS[(int) Math.round(bearing / 45.0) & 7];
	}

	public void onChunkLoad(ClientLevel level, LevelChunk chunk) {
		if (isEnabled()) {
			this.scanner.onChunkLoad(level, chunk);
		}
	}

	public void onChunkUnload(ClientLevel level, LevelChunk chunk) {
		if (isEnabled()) {
			this.scanner.onChunkUnload(level, chunk);
		}
	}

	public void onBlockChanged(ClientLevel level, BlockPos pos, BlockState state) {
		if (isEnabled()) {
			int x = SectionPos.blockToSectionCoord(pos.getX());
			int z = SectionPos.blockToSectionCoord(pos.getZ());
			this.scanner.markDirty(level, x, z, BLOCK_RESCAN_MILLIS);
			this.compare.invalidate(ChunkPos.asLong(x, z));
		}
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.level != this.level) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		double sky = this.skyHeight.get();
		double far = mc.gameRenderer.getDepthFar() * 0.9;
		if (this.showEvidence.get()) {
			drawEvidence(mc, lines, pose, camera);
		}
		if (this.showTrail.get()) {
			int color = this.trailColor.get();
			for (TrailMap.Path path : this.paths) {
				List<int[]> chunks = path.chunks();
				Vec3 previous = null;
				for (int i = 0; i < chunks.size(); i++) {
					Vec3 point = smoothed(chunks, i, sky);
					if (previous != null) {
						WorldLines.line(lines, pose, camera, previous, point, color, TRAIL_WIDTH);
					}
					previous = point;
				}
			}
		}
		int color = this.tracerColor.get();
		double length = this.tracerLength.get();
		for (TrailMap.Exit exit : this.exits) {
			Vec3 start = new Vec3(exit.chunkX() * 16 + 8, sky, exit.chunkZ() * 16 + 8);
			int ground = groundAt(mc, start);
			WorldLines.line(lines, pose, camera, new Vec3(start.x, ground, start.z), start, color, TRACER_WIDTH);
			Vec3 direction = new Vec3(exit.dirX(), 0.0, exit.dirZ());
			for (int i = 0; i < TRACER_PIECES; i++) {
				Vec3 from = start.add(direction.scale(length * i / TRACER_PIECES));
				if (from.distanceTo(camera) > far) {
					break;
				}
				Vec3 to = start.add(direction.scale(length * (i + 1) / TRACER_PIECES));
				double fade = 1.0 - 0.8 * i / (TRACER_PIECES - 1.0);
				WorldLines.line(lines, pose, camera, from, to, withAlpha(color, fade), TRACER_WIDTH);
			}
			Vec3 tip = start.add(direction.scale(Math.min(length, 64.0)));
			Vec3 side = new Vec3(-direction.z, 0.0, direction.x);
			WorldLines.line(lines, pose, camera, tip, tip.subtract(direction.scale(10.0)).add(side.scale(6.0)), color, TRACER_WIDTH);
			WorldLines.line(lines, pose, camera, tip, tip.subtract(direction.scale(10.0)).subtract(side.scale(6.0)), color, TRACER_WIDTH);
		}
	}

	private void drawEvidence(Minecraft mc, VertexConsumer lines, PoseStack.Pose pose, Vec3 camera) {
		int color = this.evidenceColor.get();
		double fallbackY = mc.player.getY();
		for (TrailMap.Evidence e : this.evidence.values()) {
			double weight = e.contact() + Math.max(0.0, e.presence());
			if (weight < 1.0) {
				continue;
			}
			double y = e.y() != Integer.MIN_VALUE ? e.y() : fallbackY;
			double x0 = e.chunkX() * 16;
			double z0 = e.chunkZ() * 16;
			int shade = withAlpha(color, Math.min(1.0, weight / 8.0));
			Vec3 a = new Vec3(x0, y, z0);
			Vec3 b = new Vec3(x0 + 16, y, z0);
			Vec3 c = new Vec3(x0 + 16, y, z0 + 16);
			Vec3 d = new Vec3(x0, y, z0 + 16);
			WorldLines.line(lines, pose, camera, a, b, shade);
			WorldLines.line(lines, pose, camera, b, c, shade);
			WorldLines.line(lines, pose, camera, c, d, shade);
			WorldLines.line(lines, pose, camera, d, a, shade);
		}
	}

	private static Vec3 smoothed(List<int[]> chunks, int index, double y) {
		double x = 0.0;
		double z = 0.0;
		int count = 0;
		for (int i = Math.max(0, index - 1); i <= Math.min(chunks.size() - 1, index + 1); i++) {
			x += chunks.get(i)[0] * 16 + 8;
			z += chunks.get(i)[1] * 16 + 8;
			count++;
		}
		return new Vec3(x / count, y, z / count);
	}

	private static int groundAt(Minecraft mc, Vec3 at) {
		BlockPos pos = BlockPos.containing(at);
		if (mc.level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
			return mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
		}
		return (int) mc.player.getY();
	}

	private static int withAlpha(int color, double fraction) {
		int alpha = (int) Math.round((color >>> 24) * Math.max(0.0, Math.min(1.0, fraction)));
		return Math.max(1, alpha) << 24 | color & 0xFFFFFF;
	}

	public void renderHud(GuiGraphics graphics, Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.level != this.level) {
			return;
		}
		TextRenderer text = TextRenderer.hud().scaled(LABEL_SCALE);
		if (this.status != null) {
			text.draw(graphics, "PlayerDi Esti: " + this.status, 4, graphics.guiHeight() - 4 - text.lineHeight(), 0xFFAAAAAA, true);
		}
		if (!this.labels.get() || this.labelTransparency.get() <= 0.0) {
			return;
		}
		Vec3 camera = ScreenProjection.camera();
		if (camera == null) {
			return;
		}
		double sky = this.skyHeight.get();
		for (int n = 0; n < this.exits.size(); n++) {
			TrailMap.Exit exit = this.exits.get(n);
			Vec3 at = new Vec3(exit.chunkX() * 16 + 8, sky + 3, exit.chunkZ() * 16 + 8);
			double[] gui = ScreenProjection.toGui(at);
			if (gui == null) {
				continue;
			}
			int bearing = (int) Math.round(exit.bearing()) % 360;
			int distance = (int) Math.round(Math.hypot(at.x - camera.x, at.z - camera.z));
			List<String> lines = List.of(compass(exit.bearing()) + " " + bearing + "°", "Direction " + (n + 1) + " · strength "
					+ String.format("%.1f", exit.strength()) + " · " + distance + "m");
			int y = (int) Math.round(gui[1]) - lines.size() * text.lineHeight();
			for (int i = 0; i < lines.size(); i++) {
				String line = lines.get(i);
				text.draw(graphics, line, (int) Math.round(gui[0] - text.width(line) / 2.0), y, labelColor(i == 0 ? this.tracerColor.get() : 0xFFE0E0E0),
						true);
				y += text.lineHeight();
			}
		}
	}

	private int labelColor(int color) {
		int alpha = (int) Math.round((color >>> 24) * this.labelTransparency.get() / 100.0);
		return Math.max(1, Math.min(255, alpha)) << 24 | color & 0xFFFFFF;
	}

	public record Direction(double x, double z, double dirX, double dirZ, double strength) {
	}

	public enum Mode {
		CLEAN_SEARCH("CleanSearch"),
		COMPARE("Compare");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
