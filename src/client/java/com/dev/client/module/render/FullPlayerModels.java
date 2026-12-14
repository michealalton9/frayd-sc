package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.FraydClient;
import com.dev.client.config.FraydPaths;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

public final class FullPlayerModels {
	static final String FOLDER = "Full Player Models";
	private static final float HAND_SHIFT = 1.0F;

	private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frayd Player Models");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final Set<Model<?>> HIDDEN = Collections.newSetFromMap(new IdentityHashMap<>());

	private static String name;
	private static CompletableFuture<FullPlayerModel> pending;
	private static Ready ready;
	private static boolean failed;
	private static int generation;
	private static Identifier white;

	private FullPlayerModels() {
	}

	private record Draw(FullPlayerModel.Mesh mesh, Identifier texture) {
	}

	private record Ready(FullPlayerModel model, List<Draw> draws, List<Identifier> textures) {
	}

	static Path folder() {
		return FraydPaths.folder().resolve(FOLDER);
	}

	static Path ensureFolder() {
		Path folder = folder();
		try {
			Files.createDirectories(folder);
		} catch (IOException e) {
			Frayd.LOGGER.warn("Couldn't create the Frayd player models folder " + folder, e);
		}
		return folder;
	}

	static List<String> files() {
		List<String> names = new ArrayList<>();
		try (Stream<Path> files = Files.list(ensureFolder())) {
			files.map(path -> path.getFileName().toString())
					.filter(file -> !file.startsWith("._") && file.toLowerCase(Locale.ROOT).endsWith(".obj"))
					.map(FullPlayerModel::stem)
					.sorted(String.CASE_INSENSITIVE_ORDER)
					.forEach(names::add);
		} catch (IOException e) {
			Frayd.LOGGER.warn("Couldn't list the Frayd player models folder", e);
		}
		return names;
	}

	static void openFolder() {
		Util.getPlatform().openPath(ensureFolder());
	}

	static void reload() {
		forget();
		ToggleNotifications.info("Player Model: reloading.");
	}

	static void forget() {
		if (pending != null) {
			pending.thenAccept(FullPlayerModels::closeImages);
		}
		pending = null;
		release();
		name = null;
		failed = false;
	}

	public static void restore() {
		for (Model<?> model : HIDDEN) {
			for (ModelPart part : model.allParts()) {
				part.skipDraw = false;
			}
		}
		HIDDEN.clear();
	}

	private static Ready current() {
		Minecraft mc = Minecraft.getInstance();
		Cosmetics cosmetics = ModuleManager.get(Cosmetics.class);
		String wanted = cosmetics.isEnabled() ? cosmetics.playerModel() : null;
		if (wanted == null) {
			if (name != null) {
				forget();
			}
			return null;
		}
		if (!wanted.equals(name)) {
			forget();
			name = wanted;
			start();
		}
		if (pending != null && pending.isDone()) {
			CompletableFuture<FullPlayerModel> done = pending;
			pending = null;
			try {
				upload(mc, done.join());
			} catch (Exception e) {
				fail(e.getCause() != null ? e.getCause() : e);
			}
		}
		return ready;
	}

	private static void start() {
		Path file = folder().resolve(name + ".obj");
		if (!Files.isRegularFile(file)) {
			fail(new IOException("there's no " + name + ".obj in " + folder()));
			return;
		}
		failed = false;
		pending = CompletableFuture.supplyAsync(() -> {
			try {
				return FullPlayerModel.load(file);
			} catch (IOException e) {
				throw new RuntimeException(e.getMessage(), e);
			}
		}, LOADER);
	}

	private static void fail(Throwable error) {
		if (failed) {
			return;
		}
		failed = true;
		Frayd.LOGGER.warn("Could not load the player model " + name, error);
		ToggleNotifications.info("Player Model: couldn't load " + name + " (" + error.getMessage() + ").");
	}

	private static void upload(Minecraft mc, FullPlayerModel model) {
		generation++;
		String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
		List<Identifier> textures = new ArrayList<>();
		Map<Path, Identifier> byPath = new java.util.HashMap<>();
		int index = 0;
		for (Map.Entry<Path, NativeImage> entry : model.images.entrySet()) {
			Identifier id = Frayd.id("dynamic/player_models/" + slug + "_" + generation + "_" + index++);
			String label = "Frayd player model " + name;
			mc.getTextureManager().register(id, new DynamicTexture(() -> label, entry.getValue()));
			textures.add(id);
			byPath.put(entry.getKey(), id);
		}
		List<Draw> draws = new ArrayList<>();
		for (FullPlayerModel.Mesh mesh : model.meshes) {
			Path texture = mesh.material().texture();
			draws.add(new Draw(mesh, texture != null ? byPath.get(texture) : white(mc)));
		}
		ready = new Ready(model, draws, textures);
		ToggleNotifications.info("Player Model: loaded " + name + ", " + model.summary + ".");
	}

	private static Identifier white(Minecraft mc) {
		if (white == null) {
			NativeImage image = new NativeImage(1, 1, false);
			image.setPixel(0, 0, -1);
			white = Frayd.id("dynamic/player_models/white");
			mc.getTextureManager().register(white, new DynamicTexture(() -> "Frayd player model white", image));
		}
		return white;
	}

	private static void closeImages(FullPlayerModel model) {
		Minecraft.getInstance().execute(() -> model.images.values().forEach(NativeImage::close));
	}

	private static void release() {
		if (ready != null) {
			Minecraft mc = Minecraft.getInstance();
			for (Identifier id : ready.textures()) {
				mc.getTextureManager().release(id);
			}
			ready = null;
		}
	}

	private static boolean mine(AvatarRenderState state) {
		Minecraft mc = Minecraft.getInstance();
		return FraydClient.isRunning() && mc.player != null && state.id == mc.player.getId() && !state.isSpectator;
	}

	private static ModelPart part(PlayerModel model, FullPlayerModel.Part part) {
		return switch (part) {
			case HEAD -> model.head;
			case BODY -> model.body;
			case RIGHT_ARM -> model.rightArm;
			case LEFT_ARM -> model.leftArm;
			case RIGHT_LEG -> model.rightLeg;
			case LEFT_LEG -> model.leftLeg;
		};
	}

	public static void adjust(Object model, Object state) {
		if (!(model instanceof PlayerModel player) || !(state instanceof AvatarRenderState avatar) || !mine(avatar)) {
			return;
		}
		Ready current = current();
		if (current == null) {
			return;
		}
		for (Map.Entry<FullPlayerModel.Part, float[]> entry : current.model().pivots.entrySet()) {
			ModelPart part = part(player, entry.getKey());
			PartPose initial = part.getInitialPose();
			float[] pivot = entry.getValue();
			part.x += pivot[0] - initial.x();
			part.y += pivot[1] - initial.y();
			part.z += pivot[2] - initial.z();
		}
	}

	public static void hide(Object object, Object state) {
		if (!(object instanceof Model<?> model)) {
			return;
		}
		boolean active = state instanceof AvatarRenderState avatar && mine(avatar) && ready != null && name != null
				&& ModuleManager.get(Cosmetics.class).isEnabled();
		if (active) {
			for (ModelPart part : model.allParts()) {
				part.skipDraw = true;
			}
			HIDDEN.add(model);
		} else if (HIDDEN.remove(model)) {
			for (ModelPart part : model.allParts()) {
				part.skipDraw = false;
			}
		}
	}

	static void submit(PlayerModel model, PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state) {
		if (!mine(state) || state.isInvisible) {
			return;
		}
		Ready current = current();
		if (current == null) {
			return;
		}
		int overlay = LivingEntityRenderer.getOverlayCoords(state, 0.0F);
		for (Draw draw : current.draws()) {
			if (draw.texture() == null) {
				continue;
			}
			FullPlayerModel.Mesh mesh = draw.mesh();
			poseStack.pushPose();
			part(model, mesh.part()).translateAndRotate(poseStack);
			float[] data = mesh.data();
			int color = mesh.material().color();
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutNoCull(draw.texture()),
					(pose, consumer) -> emit(consumer, pose, data, color, light, overlay));
			poseStack.popPose();
		}
	}

	public static boolean renderHand(PlayerModel model, PoseStack poseStack, SubmitNodeCollector collector, int light, ModelPart arm) {
		Minecraft mc = Minecraft.getInstance();
		if (!FraydClient.isRunning() || mc.player == null || !ModuleManager.get(Cosmetics.class).showsModelHand()) {
			return false;
		}
		FullPlayerModel.Part part = arm == model.rightArm ? FullPlayerModel.Part.RIGHT_ARM : arm == model.leftArm ? FullPlayerModel.Part.LEFT_ARM : null;
		Ready current = part == null ? null : current();
		if (current == null || !current.model().rigged || current.draws().stream().noneMatch(draw -> draw.mesh().part() == part)) {
			return false;
		}
		arm.resetPose();
		model.leftArm.zRot = -0.1F;
		model.rightArm.zRot = 0.1F;
		poseStack.pushPose();
		arm.translateAndRotate(poseStack);
		poseStack.translate((part == FullPlayerModel.Part.RIGHT_ARM ? -HAND_SHIFT : HAND_SHIFT) / 16.0F, 0.0F, 0.0F);
		for (Draw draw : current.draws()) {
			if (draw.mesh().part() != part || draw.texture() == null) {
				continue;
			}
			float[] data = draw.mesh().data();
			int color = draw.mesh().material().color();
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutNoCull(draw.texture()),
					(pose, consumer) -> emit(consumer, pose, data, color, light, OverlayTexture.NO_OVERLAY));
		}
		poseStack.popPose();
		return true;
	}

	private static void emit(VertexConsumer consumer, PoseStack.Pose pose, float[] data, int color, int light, int overlay) {
		for (int i = 0; i < data.length; i += FullPlayerModel.STRIDE) {
			consumer.addVertex(pose, data[i], data[i + 1], data[i + 2])
					.setColor(color)
					.setUv(data[i + 3], data[i + 4])
					.setOverlay(overlay)
					.setLight(light)
					.setNormal(pose, data[i + 5], data[i + 6], data[i + 7]);
		}
	}
}
