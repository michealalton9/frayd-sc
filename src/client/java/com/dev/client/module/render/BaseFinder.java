package com.dev.client.module.render;

import com.dev.client.config.BaseFinds;
import com.dev.client.config.BruteSeeds;
import com.dev.client.config.MapBases;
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
import com.dev.client.setting.Setting;
import com.dev.client.setting.TextSetting;
import com.dev.client.text.TextRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

public class BaseFinder extends Module {
	private static final int CLUSTER_GAP = 2;
	private static final long SAVE_DELAY_MILLIS = 5_000L;
	private static final long BLOCK_RESCAN_MILLIS = 2_000L;
	private static final long ENTITY_RESCAN_MILLIS = 1_000L;
	private static final double DRAW_DISTANCE = 1024.0;
	private static final double LABEL_DISTANCE = 384.0;
	private static final float LABEL_SCALE = 0.7F;
	private static final int FILL_ALPHA = 0x30;
	private static final int PLAYER_CHECK_TICKS = 10;
	public static final int LOOTED_COLOR = 0xFF5868EC;
	private static final int LOOTED_RANGE = 48;
	private static final float TRACER_WIDTH = 1.5F;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.CLEAN_SEARCH));
	private final NumberSetting minScore = register(new NumberSetting("Min Score", 12, 4, 60, 1, ""));
	private final HeaderSetting showHeader = register(new HeaderSetting("Show"));
	private final BooleanSetting highlight = register(new BooleanSetting("Highlight Chunks", true));
	private final BooleanSetting labels = register(new BooleanSetting("Show Labels", true));
	private final BooleanSetting tracers = register(new BooleanSetting("Tracers", true));
	private final NumberSetting boxTransparency = register(new NumberSetting("Box Transparency", 100, 0, 100, 5, "%"));
	private final NumberSetting labelTransparency = register(new NumberSetting("Label Transparency", 100, 0, 100, 5, "%"));
	private final BooleanSetting boxFlipped = register(new BooleanSetting("Box Transparency Flipped", true));
	private final BooleanSetting chatAlerts = register(new BooleanSetting("Chat Alerts", true));
	private final BooleanSetting alertSound = register(new BooleanSetting("Alert Sound", false));
	private final EnumSetting<AlertSound> alertSoundType = register(new EnumSetting<>("Alert Sound Type", AlertSound.DING)
			.onPick(sound -> sound.play(Minecraft.getInstance(), alertVolume())));
	private final NumberSetting alertVolume = register(new NumberSetting("Alert Volume", 100, 0, 100, 5, "%"));
	private final BooleanSetting showActivity = register(new BooleanSetting("Show Activity", true));
	private final ColorSetting baseColor = register(new ColorSetting("Base Color", 0xFFFF5533));
	private final ColorSetting activityColor = register(new ColorSetting("Activity Color", 0xFF55FFAA));
	private final HeaderSetting donutHeader = register(new HeaderSetting("DonutSMP"));
	private final BooleanSetting hiddenUnderground = register(new BooleanSetting("Hidden Underground", true));
	private final BooleanSetting lightLeaks = register(new BooleanSetting("Light Leaks", true));
	private final BooleanSetting soundDetector = register(new BooleanSetting("Sound Detector", true));
	private final BooleanSetting machinery = register(new BooleanSetting("Machinery Sounds", false));
	private final ColorSetting soundColor = register(new ColorSetting("Sound Color", 0xFFAA66FF));
	private final BooleanSetting peakMemory = register(new BooleanSetting("Peak Memory", true));
	private final HeaderSetting seededHeader = register(new HeaderSetting("Seeded"));
	private final TextSetting seedText = register(new TextSetting("Seed", "", 64).notSaved());
	private final ButtonSetting saveSeed = register(new ButtonSetting("Save Seed", this::saveSeed));
	private final ButtonSetting clearFinds = register(new ButtonSetting("Clear Finds", this::clearFinds));

	private static int newBases;
	private static BlockPos lastBase;

	private final boolean donut;
	private final BaseScanner scanner = new BaseScanner();
	private final BaseSeeded seeded = new BaseSeeded();
	private final BaseSounds sounds = new BaseSounds();
	private final Long2ObjectOpenHashMap<Find> finds = new Long2ObjectOpenHashMap<>();
	private final LongOpenHashSet notified = new LongOpenHashSet();
	private final Long2ObjectOpenHashMap<Set<UUID>> playersUnder = new Long2ObjectOpenHashMap<>();
	private List<Cluster> clusters = List.of();
	private boolean clustersDirty;
	private ClientLevel level;
	private Mode scannedMode;
	private boolean scannedLeaks;
	private double scoredMin = -1;
	private boolean scoredActivity;
	private Long seed;
	private int seedVersion = -1;
	private long saveAt;
	private int ticks;
	private String seededStatus;

	public BaseFinder() {
		this("BaseFinder", "Finds chunks that players have built in, dug out or spent time in, and points them out. CleanSearch scores what "
				+ "you can see, Seeded compares the world against its seed. DonutSMP has its own module, DonutFinder.", false);
	}

	protected BaseFinder(String name, String description, boolean donut) {
		super(name, Category.WORLD, description);
		this.donut = donut;
		this.mode.visibleWhen(() -> !this.donut);
		this.boxFlipped.visibleWhen(() -> false);
		this.labelTransparency.visibleWhen(this.labels::get);
		this.machinery.visibleWhen(() -> isDonut() && this.soundDetector.get());
		this.soundColor.visibleWhen(() -> isDonut() && this.soundDetector.get());
		for (Setting<?> setting : List.<Setting<?>>of(this.donutHeader, this.hiddenUnderground, this.lightLeaks, this.soundDetector, this.peakMemory)) {
			setting.visibleWhen(this::isDonut);
		}
		this.seededHeader.visibleWhen(this::isSeeded);
		this.seedText.visibleWhen(this::isSeeded);
		this.saveSeed.visibleWhen(this::isSeeded);
		this.activityColor.visibleWhen(this.showActivity::get);
		this.alertSoundType.visibleWhen(this.alertSound::get);
		this.alertVolume.visibleWhen(this.alertSound::get);
	}

	private float alertVolume() {
		return (float) (this.alertVolume.get() / 100.0);
	}

	public static void newScanTick() {
		BaseScanner.newTick();
	}

	protected boolean isDonut() {
		return this.donut;
	}

	private boolean isSeeded() {
		return !this.donut && this.mode.get() == Mode.SEEDED;
	}

	protected String prefix() {
		return getName() + ": ";
	}

	protected BaseScanner scanner() {
		return this.scanner;
	}

	private boolean remembersPeaks() {
		return isDonut() && this.peakMemory.get();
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
		saveNow(Minecraft.getInstance());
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
		this.seeded.reset();
		this.sounds.clear();
		this.finds.clear();
		this.notified.clear();
		this.playersUnder.clear();
		this.clusters = List.of();
		this.level = null;
		this.saveAt = 0L;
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
		this.seeded.reset();
	}

	private void saveSeed() {
		Minecraft mc = Minecraft.getInstance();
		OptionalLong parsed = WorldOptions.parseSeed(this.seedText.get());
		if (parsed.isEmpty()) {
			ToggleNotifications.info(prefix() + "type the world's seed first.");
			return;
		}
		String server = BruteSeeds.server(mc);
		if (server != null) {
			BruteSeeds.put(server, this.seedText.get().strip());
			this.seedVersion = BruteSeeds.version();
		}
		this.seed = parsed.getAsLong();
		this.seeded.reset();
		ToggleNotifications.info(prefix() + "seed saved" + (server != null ? " for " + server + " (StructureESP and Xray (Brute) use it too)" : "")
				+ ", comparing chunks against it...");
	}

	private void clearFinds() {
		Minecraft mc = Minecraft.getInstance();
		int count = this.finds.size();
		String server = BruteSeeds.server(mc);
		if (server != null) {
			BaseFinds.clear(server);
		}
		resetLevel();
		ToggleNotifications.info(prefix() + "cleared " + count + " find" + (count == 1 ? "" : "s") + ", searching again.");
	}

	public void tick(Minecraft mc) {
		syncSeed(mc);
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		BaseSounds.listen(mc);
		if (mc.level != this.level || this.mode.get() != this.scannedMode || this.lightLeaks.get() != this.scannedLeaks) {
			saveNow(mc);
			resetLevel();
			this.level = mc.level;
			this.scannedMode = this.mode.get();
			this.scannedLeaks = this.lightLeaks.get();
			loadPeaks(mc);
		}
		if (this.minScore.get() != this.scoredMin || this.showActivity.get() != this.scoredActivity) {
			this.scoredMin = this.minScore.get();
			this.scoredActivity = this.showActivity.get();
			rescoreAll(mc);
		}
		int radius = mc.options.getEffectiveRenderDistance();
		this.scanner.tick(mc.level, mc.player.position(), radius, new BaseScanner.Options(isDonut() && this.lightLeaks.get(), false, false, false),
				report -> scoreAround(mc, report.chunkX, report.chunkZ));
		if (isSeeded()) {
			if (this.seed == null) {
				this.seededStatus = "type the world's seed and press Save Seed";
			} else {
				this.seeded.tick(mc, this.seed, structureVersion(), this.scanner.reports().keySet(), radius, key -> score(mc, key));
				this.seededStatus = this.seeded.status();
			}
		} else {
			this.seededStatus = null;
		}
		if (isDonut() && this.hiddenUnderground.get() && ++this.ticks % PLAYER_CHECK_TICKS == 0) {
			trackPlayers(mc);
		}
		if (isDonut() && this.soundDetector.get()) {
			this.sounds.expire();
		} else {
			this.sounds.clear();
		}
		if (this.clustersDirty) {
			this.clustersDirty = false;
			recluster(mc);
		}
		if (this.saveAt != 0L && System.currentTimeMillis() >= this.saveAt) {
			saveNow(mc);
		}
	}

	private StructureVersion structureVersion() {
		StructureVersion version = ModuleManager.get(StructureEsp.class).resolvedVersion();
		return version != null ? version : StructureVersion.V1_21;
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
		if (!isEnabled()) {
			return;
		}
		int chunkX = SectionPos.blockToSectionCoord(pos.getX());
		int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
		this.scanner.markDirty(level, chunkX, chunkZ, BLOCK_RESCAN_MILLIS);
		this.seeded.invalidate(ChunkPos.asLong(chunkX, chunkZ));
	}

	public void onEntityLoad(Entity entity) {
		if (!isEnabled() || !(entity.level() instanceof ClientLevel level)) {
			return;
		}
		EntityType<?> type = entity.getType();
		boolean relevant = type == EntityType.ITEM_FRAME || type == EntityType.GLOW_ITEM_FRAME || type == EntityType.ARMOR_STAND
				|| type == EntityType.PAINTING || type == EntityType.CHEST_MINECART || type == EntityType.HOPPER_MINECART
				|| type == EntityType.FURNACE_MINECART || type == EntityType.TNT_MINECART || type == EntityType.LEASH_KNOT
				|| type == EntityType.END_CRYSTAL || type == EntityType.VILLAGER || entity instanceof TamableAnimal;
		if (relevant) {
			this.scanner.markDirty(level, entity.chunkPosition().x, entity.chunkPosition().z, ENTITY_RESCAN_MILLIS);
		}
	}

	public void onSound(SoundInstance sound) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.isSameThread()) {
			mc.execute(() -> onSound(sound));
			return;
		}
		if (!isEnabled() || !isDonut() || !this.soundDetector.get()) {
			return;
		}
		BaseSounds.Hit hit = this.sounds.hear(mc, sound, this.machinery.get());
		if (hit == null || !this.chatAlerts.get() || !this.sounds.shouldAlert(hit)) {
			return;
		}
		ToggleNotifications.info(prefix() + "heard " + hit.describe() + " with nobody in sight at " + hit.pos.getX() + " / " + hit.pos.getY()
				+ " / " + hit.pos.getZ() + (hit.underground ? " (underground)" : "") + ".");
		ping(mc);
	}

	private void trackPlayers(Minecraft mc) {
		for (Player player : mc.level.players()) {
			if (player == mc.player || player.isSpectator()) {
				continue;
			}
			ChunkPos chunk = player.chunkPosition();
			long key = chunk.toLong();
			BaseScanner.Report report = this.scanner.report(key);
			if (report == null || !report.hidden || player.getY() >= report.hiddenTop - 1) {
				continue;
			}
			Set<UUID> seen = this.playersUnder.computeIfAbsent(key, ignored -> new HashSet<>());
			if (seen.add(player.getUUID())) {
				score(mc, key);
			}
		}
	}

	private void rescoreAll(Minecraft mc) {
		LongArrayList keys = new LongArrayList(this.scanner.reports().keySet());
		for (int i = 0; i < keys.size(); i++) {
			score(mc, keys.getLong(i));
		}
	}

	private void scoreAround(Minecraft mc, int chunkX, int chunkZ) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				score(mc, ChunkPos.asLong(chunkX + dx, chunkZ + dz));
			}
		}
	}

	private void score(Minecraft mc, long key) {
		BaseScanner.Report report = this.scanner.report(key);
		if (report == null || mc.player == null) {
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
		Set<UUID> under = this.playersUnder.get(key);
		BaseScore.Options options = new BaseScore.Options(isDonut() && this.hiddenUnderground.get(), isDonut() && this.lightLeaks.get());
		BaseScore.Verdict verdict = BaseScore.judge(report, nearby, options, isSeeded() ? this.seeded.result(key) : null,
				under == null ? 0 : under.size());
		boolean qualifies = verdict.qualifies(this.minScore.get());
		boolean base = qualifies;
		boolean activity = !qualifies && verdict.activity() && this.showActivity.get();
		Find old = this.finds.get(key);
		if (base || activity) {
			Find find = new Find(report.chunkX, report.chunkZ, verdict.y(), verdict.score(), verdict.reasons(), verdict.notes(),
					base, verdict.activityText(), report.hidden ? report.hiddenTop : Integer.MIN_VALUE);
			if (remembersPeaks() && old != null && old.base && old.score >= find.score) {
				return;
			}
			if (!find.equals(old)) {
				this.finds.put(key, find);
				this.clustersDirty = true;
				if (base && remembersPeaks()) {
					this.saveAt = System.currentTimeMillis() + SAVE_DELAY_MILLIS;
				}
			}
		} else if (old != null && !(remembersPeaks() && old.base)) {
			this.finds.remove(key);
			this.clustersDirty = true;
		}
	}

	private void recluster(Minecraft mc) {
		List<Long> keys = new ArrayList<>();
		for (Long2ObjectMap.Entry<Find> entry : this.finds.long2ObjectEntrySet()) {
			if (entry.getValue().base) {
				keys.add(entry.getLongKey());
			}
		}
		Map<Long, Integer> group = new HashMap<>();
		List<List<Long>> groups = new ArrayList<>();
		for (long key : keys) {
			if (group.containsKey(key)) {
				continue;
			}
			List<Long> members = new ArrayList<>();
			List<Long> stack = new ArrayList<>(List.of(key));
			group.put(key, groups.size());
			while (!stack.isEmpty()) {
				long current = stack.remove(stack.size() - 1);
				members.add(current);
				for (long other : keys) {
					if (!group.containsKey(other) && Math.abs(ChunkPos.getX(other) - ChunkPos.getX(current)) <= CLUSTER_GAP
							&& Math.abs(ChunkPos.getZ(other) - ChunkPos.getZ(current)) <= CLUSTER_GAP) {
						group.put(other, groups.size());
						stack.add(other);
					}
				}
			}
			groups.add(members);
		}
		List<Cluster> clusters = new ArrayList<>();
		for (List<Long> members : groups) {
			long bestKey = members.get(0);
			for (long member : members) {
				if (this.finds.get(member).score > this.finds.get(bestKey).score) {
					bestKey = member;
				}
			}
			Cluster cluster = new Cluster(this.finds.get(bestKey), members.size());
			clusters.add(cluster);
			boolean known = false;
			for (long member : members) {
				known |= this.notified.contains(member);
			}
			this.notified.addAll(members);
			Find best = cluster.best();
			remember(mc, best);
			if (!known) {
				newBases++;
				lastBase = new BlockPos(best.chunkX * 16 + 8, best.y, best.chunkZ * 16 + 8);
				announce(mc, cluster);
			}
		}
		this.clusters = clusters;
	}

	private void remember(Minecraft mc, Find best) {
		String server = BruteSeeds.server(mc);
		if (server == null || mc.level == null) {
			return;
		}
		MapBases.ensure(server);
		MapBases.record(mc.level.dimension().identifier().toString(), best.chunkX * 16 + 8, best.y, best.chunkZ * 16 + 8, best.score, best.reasons,
				false);
	}

	int baseColor() {
		return this.baseColor.get();
	}

	public int newBases() {
		return newBases;
	}

	public BlockPos lastBase() {
		return lastBase;
	}

	private void announce(Minecraft mc, Cluster cluster) {
		if (!this.chatAlerts.get()) {
			return;
		}
		Find best = cluster.best();
		StringBuilder text = new StringBuilder(prefix() + "possible base at ").append(best.chunkX * 16 + 8).append(" / ").append(best.y)
				.append(" / ").append(best.chunkZ * 16 + 8).append(", score ").append(Math.round(best.score));
		if (cluster.chunks() > 1) {
			text.append(" over ").append(cluster.chunks()).append(" chunks");
		}
		if (!best.reasons.isEmpty()) {
			text.append(" (").append(String.join(", ", best.reasons)).append(")");
		}
		text.append('.');
		for (String note : best.notes) {
			text.append(" Note: ").append(note).append('.');
		}
		ToggleNotifications.info(text.toString());
		ping(mc);
	}

	private void ping(Minecraft mc) {
		if (this.alertSound.get()) {
			this.alertSoundType.get().play(mc, alertVolume());
		}
	}

	private void loadPeaks(Minecraft mc) {
		if (!remembersPeaks() || mc.level == null) {
			return;
		}
		String server = BruteSeeds.server(mc);
		if (server == null) {
			return;
		}
		for (Map.Entry<String, BaseFinds.Saved> entry : BaseFinds.load(server, mc.level.dimension().identifier().toString()).entrySet()) {
			String[] parts = entry.getKey().split(",");
			if (parts.length != 2) {
				continue;
			}
			try {
				int x = Integer.parseInt(parts[0]);
				int z = Integer.parseInt(parts[1]);
				BaseFinds.Saved saved = entry.getValue();
				long key = ChunkPos.asLong(x, z);
				this.finds.put(key, new Find(x, z, saved.y(), saved.score(), saved.reasons(), List.of("remembered"), true, "",
						Integer.MIN_VALUE));
				this.notified.add(key);
			} catch (NumberFormatException ignored) {
			}
		}
		this.clustersDirty = true;
	}

	private void saveNow(Minecraft mc) {
		if (this.saveAt == 0L || this.level == null) {
			this.saveAt = 0L;
			return;
		}
		this.saveAt = 0L;
		String server = BruteSeeds.server(mc);
		if (server == null) {
			return;
		}
		Map<String, BaseFinds.Saved> saved = new HashMap<>();
		long now = System.currentTimeMillis();
		for (Find find : this.finds.values()) {
			if (find.base) {
				saved.put(find.chunkX + "," + find.chunkZ, new BaseFinds.Saved(find.score, find.y, find.reasons, false, now));
			}
		}
		BaseFinds.save(server, this.level.dimension().identifier().toString(), saved);
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.level != this.level) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		VertexConsumer quads = WorldBuffers.get().getBuffer(WorldRenderTypes.QUADS_SEE_THROUGH);
		List<MapBases.Base> looted = lootedHere(mc);
		if (this.tracers.get() && !this.clusters.isEmpty() && mc.player != null) {
			TracerStart start = TracerStart.of(mc, false);
			double reach = mc.options.getEffectiveRenderDistance() * 16.0;
			for (Cluster cluster : this.clusters) {
				Find best = cluster.best();
				if (Math.abs(best.chunkX * 16 + 8 - mc.player.getX()) > reach || Math.abs(best.chunkZ * 16 + 8 - mc.player.getZ()) > reach) {
					continue;
				}
				start.line(lines, new Vec3(best.chunkX * 16 + 8, best.y + 1, best.chunkZ * 16 + 8), color(best, looted), TRACER_WIDTH);
			}
		}
		if (!this.highlight.get()) {
			return;
		}
		for (Find find : this.finds.values()) {
			if (!find.base && !this.showActivity.get()) {
				continue;
			}
			AABB box = new AABB(find.chunkX * 16, find.y - 1, find.chunkZ * 16, find.chunkX * 16 + 16, find.y + 3, find.chunkZ * 16 + 16);
			if (box.getCenter().distanceTo(camera) > DRAW_DISTANCE) {
				continue;
			}
			int color = color(find, looted);
			WorldLines.filledBox(quads, pose, camera, box, faded(color, FILL_ALPHA));
			WorldLines.box(lines, pose, camera, box, faded(color, color >>> 24));
		}
		int sound = this.soundColor.get();
		for (BaseSounds.Hit hit : this.sounds.hits()) {
			AABB box = new AABB(hit.pos).inflate(0.15);
			WorldLines.filledBox(quads, pose, camera, box, faded(sound, FILL_ALPHA));
			WorldLines.box(lines, pose, camera, box, faded(sound, sound >>> 24));
		}
	}

	private int faded(int color, int alpha) {
		int scaled = (int) Math.round(alpha * this.boxTransparency.get() / 100.0);
		return Math.max(0, Math.min(255, scaled)) << 24 | color & 0xFFFFFF;
	}

	public List<Spot> spotsNear(double x, double z, double range) {
		List<Spot> spots = new ArrayList<>();
		for (Cluster cluster : this.clusters) {
			Find best = cluster.best();
			double cx = best.chunkX * 16 + 8;
			double cz = best.chunkZ * 16 + 8;
			if (Math.abs(cx - x) <= range && Math.abs(cz - z) <= range) {
				spots.add(new Spot(new BlockPos((int) cx, best.y, (int) cz), best.score));
			}
		}
		spots.sort((a, b) -> Float.compare(b.score(), a.score()));
		return spots;
	}

	private static List<MapBases.Base> lootedHere(Minecraft mc) {
		String server = BruteSeeds.server(mc);
		if (server == null || mc.level == null) {
			return List.of();
		}
		MapBases.ensure(server);
		String dimension = mc.level.dimension().identifier().toString();
		List<MapBases.Base> looted = new ArrayList<>();
		for (MapBases.Base base : MapBases.all()) {
			if (base.looted() != null && base.dimension().equals(dimension)) {
				looted.add(base);
			}
		}
		return looted;
	}

	private int color(Find find, List<MapBases.Base> looted) {
		if (find.base) {
			int x = find.chunkX * 16 + 8;
			int z = find.chunkZ * 16 + 8;
			for (MapBases.Base base : looted) {
				if (Math.abs(base.x() - x) <= LOOTED_RANGE && Math.abs(base.z() - z) <= LOOTED_RANGE) {
					return LOOTED_COLOR;
				}
			}
		}
		return color(find);
	}

	private int color(Find find) {
		if (!find.base) {
			return this.activityColor.get();
		}
		return this.baseColor.get();
	}

	public void renderHud(GuiGraphics graphics, Minecraft mc) {
		if (!isEnabled() || !this.labels.get() || mc.level == null || mc.level != this.level) {
			return;
		}
		if (this.labelTransparency.get() <= 0.0) {
			if (this.seededStatus != null && isSeeded()) {
				TextRenderer.hud().scaled(LABEL_SCALE).draw(graphics, prefix() + this.seededStatus, 4,
						graphics.guiHeight() - 4 - TextRenderer.hud().scaled(LABEL_SCALE).lineHeight(), 0xFFAAAAAA, true);
			}
			return;
		}
		TextRenderer text = TextRenderer.hud().scaled(LABEL_SCALE);
		Vec3 camera = ScreenProjection.camera();
		List<MapBases.Base> looted = lootedHere(mc);
		for (Cluster cluster : this.clusters) {
			Find best = cluster.best();
			int color = color(best, looted);
			List<String> lines = new ArrayList<>();
			lines.add((color == LOOTED_COLOR ? "Looted base " : "Base ") + Math.round(best.score) + (cluster.chunks() > 1 ? " · " + cluster.chunks() + " chunks" : ""));
			if (!best.reasons.isEmpty()) {
				lines.add(String.join(", ", best.reasons.subList(0, Math.min(2, best.reasons.size()))));
			}
			if (best.hiddenTop != Integer.MIN_VALUE) {
				lines.add("Underground hidden below Y " + best.hiddenTop);
			}
			if (!best.notes.isEmpty()) {
				lines.add(best.notes.get(0));
			}
			label(graphics, text, camera, new Vec3(best.chunkX * 16 + 8, best.y + 4, best.chunkZ * 16 + 8), lines, color);
		}
		if (this.showActivity.get()) {
			for (Find find : this.finds.values()) {
				if (!find.base) {
					label(graphics, text, camera, new Vec3(find.chunkX * 16 + 8, find.y + 4, find.chunkZ * 16 + 8),
							List.of("Activity: " + find.activityText), color(find));
				}
			}
		}
		for (BaseSounds.Hit hit : this.sounds.hits()) {
			label(graphics, text, camera, Vec3.atCenterOf(hit.pos).add(0.0, 0.8, 0.0),
					List.of(hit.describe() + " · " + hit.ageSeconds() + "s ago" + (hit.underground ? " · underground" : "")), this.soundColor.get());
		}
		if (this.seededStatus != null && isSeeded()) {
			text.draw(graphics, prefix() + this.seededStatus, 4, graphics.guiHeight() - 4 - text.lineHeight(), 0xFFAAAAAA, true);
		}
	}

	private void label(GuiGraphics graphics, TextRenderer text, Vec3 camera, Vec3 at, List<String> lines, int color) {
		if (camera == null || at.distanceTo(camera) > LABEL_DISTANCE) {
			return;
		}
		double[] gui = ScreenProjection.toGui(at);
		if (gui == null) {
			return;
		}
		int y = (int) Math.round(gui[1]) - lines.size() * text.lineHeight();
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			int width = text.width(line);
			text.draw(graphics, line, (int) Math.round(gui[0] - width / 2.0), y, labelColor(i == 0 ? color : 0xFFE0E0E0), true);
			y += text.lineHeight();
		}
	}

	private int labelColor(int color) {
		int alpha = (int) Math.round((color >>> 24) * this.labelTransparency.get() / 100.0);
		return Math.max(1, Math.min(255, alpha)) << 24 | color & 0xFFFFFF;
	}

	public enum Mode {
		CLEAN_SEARCH("CleanSearch"),
		SEEDED("Seeded");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	private record Find(int chunkX, int chunkZ, int y, float score, List<String> reasons, List<String> notes, boolean base,
			String activityText, int hiddenTop) {
	}

	private record Cluster(Find best, int chunks) {
	}

	public record Spot(BlockPos pos, float score) {
	}
}
