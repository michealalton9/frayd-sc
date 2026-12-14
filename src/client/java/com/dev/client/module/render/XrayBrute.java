package com.dev.client.module.render;

import com.dev.client.config.BruteSeeds;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.TextSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;

public class XrayBrute extends Module {
	private static final float LINE_WIDTH = 1.5F;

	private final TextSetting seedText = register(new TextSetting("Seed", "", 64).notSaved());
	private final ButtonSetting calculate = register(new ButtonSetting("Calculate", this::calculate));
	private final ButtonSetting checkAccuracy = register(new ButtonSetting("Check Accuracy", this::checkAccuracy));
	private final NumberSetting range = register(new NumberSetting("Range", 32, 16, 128, 1, " blocks"));
	private final BooleanSetting outlines = register(new BooleanSetting("Outlines", true));
	private final NumberSetting nearbyEdges = register(new NumberSetting("Nearby Edges", 5, 0, 10, 1, " blocks"));
	private final Map<OreKind, BooleanSetting> shown = new EnumMap<>(OreKind.class);

	private final Map<Long, PredictedOres> chunks = new HashMap<>();
	private final Map<BlockState, CachedModel> models = new HashMap<>();
	private final Map<BlockState, CachedSprites> sprites = new HashMap<>();
	private ClientLevel level;
	private CompletableFuture<SeedWorld> world;
	private Long seed;
	private boolean autoCheck;
	private int seedVersion = -1;

	public XrayBrute() {
		super("Xray (Brute)", Category.WORLD, "Hides every block and shows where ores really generate, worked out from the world's seed.");
		this.nearbyEdges.displayAs(value -> value == 0 ? "Off" : (int) value + " blocks");
		register(new HeaderSetting("Ores"));
		for (OreKind kind : OreKind.values()) {
			this.shown.put(kind, register(new BooleanSetting(kind.label(), true)));
		}
	}

	@Override
	protected void onEnable() {
		XrayFilter.sync(Minecraft.getInstance());
		XrayFilter.warnUnsupportedSodium();
		if (this.seed == null) {
			loadSeed(Minecraft.getInstance());
		}
		if (this.seed == null) {
			ToggleNotifications.info("Xray (Brute): type the world's seed and press Calculate.");
		} else {
			this.autoCheck = true;
		}
	}

	@Override
	protected void onDisable() {
		XrayFilter.sync(Minecraft.getInstance());
		closeWorld();
	}

	public void onJoin(Minecraft mc) {
		this.seed = null;
		this.seedText.set("");
		closeWorld();
		loadSeed(mc);
		this.autoCheck = this.seed != null;
	}

	private void loadSeed(Minecraft mc) {
		String server = BruteSeeds.server(mc);
		if (server == null) {
			return;
		}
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
		closeWorld();
		this.autoCheck = this.seed != null;
	}

	private void calculate() {
		Minecraft mc = Minecraft.getInstance();
		OptionalLong parsed = WorldOptions.parseSeed(this.seedText.get());
		if (parsed.isEmpty()) {
			ToggleNotifications.info("Xray (Brute): type the world's seed first.");
			return;
		}
		String server = BruteSeeds.server(mc);
		if (server != null) {
			BruteSeeds.put(server, this.seedText.get().strip());
			this.seedVersion = BruteSeeds.version();
		}
		this.seed = parsed.getAsLong();
		closeWorld();
		this.autoCheck = true;
		ToggleNotifications.info("Xray (Brute): seed saved" + (server != null ? " for " + server : "") + ", generating the world...");
	}

	private void checkAccuracy() {
		Minecraft mc = Minecraft.getInstance();
		SeedWorld world = readyWorld();
		if (!isEnabled() || world == null || mc.player == null || mc.level != this.level) {
			ToggleNotifications.info("Xray (Brute): turn it on and press Calculate first.");
			return;
		}
		BruteAccuracy.check(mc, world, this.chunks, false);
	}

	private SeedWorld readyWorld() {
		if (this.world == null || !this.world.isDone() || this.world.isCompletedExceptionally()) {
			return null;
		}
		return this.world.join();
	}

	private void closeWorld() {
		if (this.world != null) {
			this.world.thenAccept(world -> {
				if (world != null) {
					world.close();
				}
			});
		}
		this.world = null;
		this.chunks.clear();
	}

	public void tick(Minecraft mc) {
		syncSeed(mc);
		if (!isEnabled() || mc.level == null || mc.player == null || this.seed == null) {
			return;
		}
		if (mc.level != this.level || this.world == null) {
			closeWorld();
			this.level = mc.level;
			this.world = SeedWorld.create(mc.level, this.seed);
		}
		SeedWorld world = readyWorld();
		if (world == null) {
			return;
		}
		ChunkPos center = mc.player.chunkPosition();
		int radius = (int) Math.ceil(this.range.get() / 16.0) + 1;
		world.track(center.x, center.z, radius);
		this.chunks.keySet().removeIf(key -> Math.max(Math.abs(ChunkPos.getX(key) - center.x), Math.abs(ChunkPos.getZ(key) - center.z)) > radius + 1);
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				long key = ChunkPos.asLong(center.x + dx, center.z + dz);
				if (!this.chunks.containsKey(key)) {
					PredictedOres ores = world.request(center.x + dx, center.z + dz);
					if (ores != null) {
						this.chunks.put(key, ores);
					}
				}
			}
		}
		if (this.autoCheck && BruteAccuracy.ready(mc, world, this.chunks)) {
			this.autoCheck = false;
			BruteAccuracy.check(mc, world, this.chunks, true);
		}
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		Vec3 eye = mc.player.getEyePosition();
		double reach = this.range.get();
		double reachSquared = reach * reach;
		MultiBufferSource buffers = WorldBuffers.get();
		VertexConsumer blocks = buffers.getBuffer(WorldRenderTypes.TEXTURED_BLOCKS);
		renderEdges(mc, blocks, camera);
		if (this.seed == null || mc.level != this.level) {
			return;
		}
		VertexConsumer lines = this.outlines.get() ? buffers.getBuffer(WorldRenderTypes.BLOCK_LINES) : null;
		PoseStack poseStack = new PoseStack();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (PredictedOres chunk : this.chunks.values()) {
			long[] positions = chunk.positions();
			for (int i = 0; i < positions.length; i++) {
				OreKind kind = chunk.kinds()[i];
				if (kind == null || !this.shown.get(kind).get()) {
					continue;
				}
				pos.set(positions[i]);
				if (eye.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > reachSquared) {
					continue;
				}
				if (!mc.level.getBlockState(pos).canOcclude()) {
					continue;
				}
				poseStack.pushPose();
				poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
				for (BakedQuad quad : quads(mc, chunk.states()[i])) {
					blocks.putBulkData(poseStack.last(), quad, 1.0F, 1.0F, 1.0F, 1.0F, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
				}
				poseStack.popPose();
				if (lines != null) {
					WorldLines.box(lines, WorldBuffers.pose(), camera, new AABB(pos), kind.color(), LINE_WIDTH);
				}
			}
		}
	}

	private List<BakedQuad> quads(Minecraft mc, BlockState state) {
		BlockStateModel model = mc.getBlockRenderer().getBlockModel(state);
		CachedModel cached = this.models.get(state);
		if (cached == null || cached.model() != model) {
			List<BakedQuad> quads = new ArrayList<>();
			for (BlockModelPart part : model.collectParts(RandomSource.create(42L))) {
				for (Direction direction : Direction.values()) {
					quads.addAll(part.getQuads(direction));
				}
				quads.addAll(part.getQuads(null));
			}
			cached = new CachedModel(model, List.copyOf(quads));
			this.models.put(state, cached);
		}
		return cached.quads();
	}

	private void renderEdges(Minecraft mc, VertexConsumer blocks, Vec3 camera) {
		int radius = this.nearbyEdges.get().intValue();
		if (radius <= 0) {
			return;
		}
		PoseStack.Pose pose = WorldBuffers.pose();
		BlockPos center = mc.player.blockPosition();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dy = -radius; dy <= radius; dy++) {
				for (int dz = -radius; dz <= radius; dz++) {
					pos.setWithOffset(center, dx, dy, dz);
					BlockState state = mc.level.getBlockState(pos);
					if (state.isAir() || state.getBlock() instanceof LiquidBlock) {
						continue;
					}
					for (Direction face : Direction.values()) {
						neighbor.setWithOffset(pos, face);
						if (mc.level.getBlockState(neighbor).canOcclude()) {
							continue;
						}
						FaceEdges.draw(blocks, pose, pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z, face,
								sprite(mc, state, face));
					}
				}
			}
		}
	}

	private TextureAtlasSprite sprite(Minecraft mc, BlockState state, Direction face) {
		BlockStateModel model = mc.getBlockRenderer().getBlockModel(state);
		CachedSprites cached = this.sprites.get(state);
		if (cached == null || cached.model() != model) {
			TextureAtlasSprite[] faces = new TextureAtlasSprite[Direction.values().length];
			for (BlockModelPart part : model.collectParts(RandomSource.create(42L))) {
				for (Direction direction : Direction.values()) {
					if (faces[direction.ordinal()] == null && !part.getQuads(direction).isEmpty()) {
						faces[direction.ordinal()] = part.getQuads(direction).getFirst().sprite();
					}
				}
			}
			for (int i = 0; i < faces.length; i++) {
				if (faces[i] == null) {
					faces[i] = model.particleIcon();
				}
			}
			cached = new CachedSprites(model, faces);
			this.sprites.put(state, cached);
		}
		return cached.faces()[face.ordinal()];
	}

	private record CachedModel(BlockStateModel model, List<BakedQuad> quads) {
	}

	private record CachedSprites(BlockStateModel model, TextureAtlasSprite[] faces) {
	}
}
