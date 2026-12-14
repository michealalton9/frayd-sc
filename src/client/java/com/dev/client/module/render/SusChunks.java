package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.text.TextRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public class SusChunks extends Module {
	private static final long BLOCK_RESCAN_MILLIS = 2_000L;
	private static final double DRAW_DISTANCE = 1024.0;
	private static final double LABEL_DISTANCE = 256.0;
	private static final int FILL_ALPHA = 0x28;

	private final NumberSetting minScore = register(new NumberSetting("Min Sus Score", 4, 1, 30, 1, ""));
	private final BooleanSetting highlight = register(new BooleanSetting("Highlight Chunks", true));
	private final BooleanSetting labels = register(new BooleanSetting("Show Labels", true));
	private final BooleanSetting chatAlerts = register(new BooleanSetting("Chat Alerts", false));
	private final ColorSetting color = register(new ColorSetting("Color", 0xFFFFDD33));
	private final NumberSetting boxTransparency = register(new NumberSetting("Box Transparency", 100, 0, 100, 5, "%"));
	private final NumberSetting labelTransparency = register(new NumberSetting("Label Transparency", 100, 0, 100, 5, "%"));
	private final BooleanSetting boxFlipped = register(new BooleanSetting("Box Transparency Flipped", true));
	private final HeaderSetting signalsHeader = register(new HeaderSetting("Signals"));
	private final BooleanSetting deepslate = register(new BooleanSetting("Odd Deepslate", true));
	private final BooleanSetting leaves = register(new BooleanSetting("Placed Leaves", true));
	private final BooleanSetting growth = register(new BooleanSetting("Kelp And Amethyst", true));
	private final BooleanSetting digging = register(new BooleanSetting("Shafts And Tunnels", true));
	private final BooleanSetting leaks = register(new BooleanSetting("Fake Layer Leaks", true));
	private final BooleanSetting oddities = register(new BooleanSetting("Spawners And Farms", true));
	private final BooleanSetting plants = register(new BooleanSetting("Odd Plants", true));

	private final BaseScanner scanner = new BaseScanner();
	private final Long2ObjectOpenHashMap<Sus> found = new Long2ObjectOpenHashMap<>();
	private final LongOpenHashSet announced = new LongOpenHashSet();
	private ClientLevel level;
	private boolean scannedLeaks;
	private SusScore.Toggles scoredToggles;
	private double scoredMin = -1;

	public SusChunks() {
		super("SusChunks", Category.WORLD, "Marks chunks with small signs a player has been there: sideways or crafted deepslate, placed leaves, "
				+ "planted or grown kelp, grown amethyst, dug shafts and 1x2 tunnels, holes in the bedrock floor, and things leaking through a "
				+ "server's fake underground layer.");
		this.boxFlipped.visibleWhen(() -> false);
		this.labelTransparency.visibleWhen(this.labels::get);
	}

	@Override
	protected void onEnable() {
		reset();
	}

	@Override
	protected void onDisable() {
		reset();
	}

	private void reset() {
		this.scanner.reset();
		this.found.clear();
		this.announced.clear();
		this.level = null;
	}

	private SusScore.Toggles toggles() {
		return new SusScore.Toggles(this.deepslate.get(), this.leaves.get(), this.growth.get(), this.digging.get(), this.leaks.get(),
				this.oddities.get(), this.plants.get());
	}

	public void tick(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		if (mc.level != this.level || this.leaks.get() != this.scannedLeaks) {
			reset();
			this.level = mc.level;
			this.scannedLeaks = this.leaks.get();
		}
		SusScore.Toggles toggles = toggles();
		if (!toggles.equals(this.scoredToggles) || this.minScore.get() != this.scoredMin) {
			this.scoredToggles = toggles;
			this.scoredMin = this.minScore.get();
			for (long key : this.scanner.reports().keySet().toLongArray()) {
				score(mc, key);
			}
		}
		this.scanner.tick(mc.level, mc.player.position(), mc.options.getEffectiveRenderDistance(), new BaseScanner.Options(this.leaks.get(), true, true, false),
				report -> {
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							score(mc, ChunkPos.asLong(report.chunkX + dx, report.chunkZ + dz));
						}
					}
				});
	}

	private void score(Minecraft mc, long key) {
		BaseScanner.Report report = this.scanner.report(key);
		if (report == null) {
			this.found.remove(key);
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
		SusScore.Verdict verdict = SusScore.judge(report, nearby, toggles());
		if (verdict.score() < this.minScore.get()) {
			this.found.remove(key);
			return;
		}
		this.found.put(key, new Sus(report.chunkX, report.chunkZ, verdict.y(), verdict.score(), verdict.reasons()));
		if (this.chatAlerts.get() && this.announced.add(key)) {
			ToggleNotifications.info("SusChunks: chunk at " + (report.chunkX * 16 + 8) + " / " + verdict.y() + " / " + (report.chunkZ * 16 + 8)
					+ " (" + String.join(", ", verdict.reasons()) + ").");
		}
	}

	public void onChunkLoad(ClientLevel level, LevelChunk chunk) {
		if (isEnabled()) {
			this.scanner.onChunkLoad(level, chunk);
		}
	}

	public void onChunkUnload(ClientLevel level, LevelChunk chunk) {
		if (isEnabled()) {
			this.scanner.onChunkUnload(level, chunk);
			this.found.remove(chunk.getPos().toLong());
		}
	}

	public void onBlockChanged(ClientLevel level, BlockPos pos, BlockState state) {
		if (isEnabled()) {
			this.scanner.markDirty(level, SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()), BLOCK_RESCAN_MILLIS);
		}
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || !this.highlight.get() || mc.level == null || mc.level != this.level) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		VertexConsumer quads = WorldBuffers.get().getBuffer(WorldRenderTypes.QUADS_SEE_THROUGH);
		int color = this.color.get();
		for (Sus sus : this.found.values()) {
			AABB box = new AABB(sus.chunkX * 16, sus.y, sus.chunkZ * 16, sus.chunkX * 16 + 16, sus.y + 1, sus.chunkZ * 16 + 16);
			if (box.getCenter().distanceTo(camera) > DRAW_DISTANCE) {
				continue;
			}
			WorldLines.filledBox(quads, pose, camera, box, faded(color, FILL_ALPHA));
			WorldLines.box(lines, pose, camera, box, faded(color, color >>> 24));
		}
	}

	private int faded(int color, int alpha) {
		int scaled = (int) Math.round(alpha * this.boxTransparency.get() / 100.0);
		return Math.max(0, Math.min(255, scaled)) << 24 | color & 0xFFFFFF;
	}

	public void renderHud(GuiGraphics graphics, Minecraft mc) {
		if (!isEnabled() || !this.labels.get() || mc.level == null || mc.level != this.level) {
			return;
		}
		TextRenderer text = TextRenderer.hud().scaled(0.7F);
		Vec3 camera = ScreenProjection.camera();
		if (camera == null) {
			return;
		}
		for (Sus sus : this.found.values()) {
			Vec3 at = new Vec3(sus.chunkX * 16 + 8, sus.y + 2, sus.chunkZ * 16 + 8);
			if (at.distanceTo(camera) > LABEL_DISTANCE) {
				continue;
			}
			double[] gui = ScreenProjection.toGui(at);
			if (gui == null) {
				continue;
			}
			if (this.labelTransparency.get() <= 0.0) {
				return;
			}
			List<String> lines = List.of("Sus " + Math.round(sus.score), String.join(", ", sus.reasons.subList(0, Math.min(2, sus.reasons.size()))));
			int y = (int) Math.round(gui[1]) - lines.size() * text.lineHeight();
			for (int i = 0; i < lines.size(); i++) {
				String line = lines.get(i);
				text.draw(graphics, line, (int) Math.round(gui[0] - text.width(line) / 2.0), y, labelColor(i == 0 ? this.color.get() : 0xFFE0E0E0), true);
				y += text.lineHeight();
			}
		}
	}

	private int labelColor(int color) {
		int alpha = (int) Math.round((color >>> 24) * this.labelTransparency.get() / 100.0);
		return Math.max(1, Math.min(255, alpha)) << 24 | color & 0xFFFFFF;
	}

	private record Sus(int chunkX, int chunkZ, int y, float score, List<String> reasons) {
	}
}
