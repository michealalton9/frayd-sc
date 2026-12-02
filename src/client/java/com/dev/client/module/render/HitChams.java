package com.dev.client.module.render;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class HitChams extends Module {
	private static final Set<String> LAYERS = Set.of("hat", "jacket", "left_sleeve", "right_sleeve", "left_pants", "right_pants");
	private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
	private static final int MAX_HOLOGRAMS = 32;
	private static final float UNIT = 1.0F / 16.0F;
	private static final float MODEL_OFFSET = -1.501F;

	private final ColorSetting fillColor = register(new ColorSetting("Fill Color", 0x5500E5FF));
	private final ColorSetting outlineColor = register(new ColorSetting("Outline Color", 0xFF00E5FF));
	private final NumberSetting lineWidth = register(new NumberSetting("Line Width", 2, 0.5, 5, 0.5, ""));
	private final NumberSetting fadeTime = register(new NumberSetting("Fade Time", 1, 0.1, 5, 0.1, " s"));
	private final BooleanSetting throughWalls = register(new BooleanSetting("Through Walls", true));

	private final Map<Integer, AvatarRenderState> latest = new HashMap<>();
	private final List<Hologram> holograms = new ArrayList<>();

	public HitChams() {
		super("HitChams", Category.RENDER, "Leaves a fading hologram of a player where you hit them, frozen in the pose they were in.");
	}

	@Override
	protected void onDisable() {
		this.latest.clear();
		this.holograms.clear();
	}

	public void capture(Minecraft mc, LevelRenderState levelState) {
		if (!isEnabled() || mc.player == null) {
			return;
		}
		this.latest.clear();
		for (EntityRenderState state : levelState.entityRenderStates) {
			if (state instanceof AvatarRenderState avatar && avatar.id != mc.player.getId()) {
				this.latest.put(avatar.id, avatar);
			}
		}
	}

	public void onDamage(ClientboundDamageEventPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		Entity target = mc.level.getEntity(packet.entityId());
		if (!(target instanceof Player) || target == mc.player || packet.getSource(mc.level).getEntity() != mc.player) {
			return;
		}
		EntityRenderState pose = this.latest.get(target.getId());
		if (pose == null) {
			pose = mc.getEntityRenderDispatcher().extractEntity(target, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
		if (!(pose instanceof AvatarRenderState avatar)) {
			return;
		}
		Hologram hologram = build(mc, avatar);
		if (hologram == null) {
			return;
		}
		this.holograms.add(hologram);
		if (this.holograms.size() > MAX_HOLOGRAMS) {
			this.holograms.remove(0);
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private Hologram build(Minecraft mc, AvatarRenderState state) {
		if (!(mc.getEntityRenderDispatcher().getRenderer(state) instanceof LivingEntityRenderer renderer)) {
			return null;
		}
		List<float[]> faces = new ArrayList<>();
		List<float[]> edges = new ArrayList<>();
		try {
			EntityModel model = renderer.getModel();
			model.setupAnim(state);
			PoseStack poseStack = new PoseStack();
			Vec3 offset = renderer.getRenderOffset(state);
			poseStack.translate(offset.x, offset.y, offset.z);
			poseStack.scale(state.scale, state.scale, state.scale);
			Access.setupRotations(renderer, state, poseStack, state.bodyRot, state.scale);
			poseStack.scale(-1.0F, -1.0F, 1.0F);
			Access.rendererScale(renderer, state, poseStack);
			poseStack.translate(0.0F, MODEL_OFFSET, 0.0F);
			model.root().visit(poseStack, (pose, path, index, cube) -> {
				String[] names = Arrays.stream(path.split("/")).filter(name -> !name.isEmpty()).toArray(String[]::new);
				if (names.length > 0 && LAYERS.contains(names[names.length - 1])) {
					return;
				}
				addCube(pose.pose(), cube, faces, edges);
			});
		} catch (RuntimeException e) {
			return null;
		}
		long life = Math.max(1L, Math.round(this.fadeTime.get() * 1000.0));
		return new Hologram(mc.level, new Vec3(state.x, state.y, state.z), faces.toArray(new float[0][]), edges.toArray(new float[0][]),
				System.currentTimeMillis(), life);
	}

	private static void addCube(Matrix4f pose, ModelPart.Cube cube, List<float[]> faces, List<float[]> edges) {
		float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		Vector3f point = new Vector3f();
		for (ModelPart.Polygon polygon : cube.polygons) {
			float[] face = new float[12];
			ModelPart.Vertex[] vertices = polygon.vertices();
			for (int i = 0; i < 4 && i < vertices.length; i++) {
				ModelPart.Vertex vertex = vertices[i];
				min[0] = Math.min(min[0], vertex.x());
				min[1] = Math.min(min[1], vertex.y());
				min[2] = Math.min(min[2], vertex.z());
				max[0] = Math.max(max[0], vertex.x());
				max[1] = Math.max(max[1], vertex.y());
				max[2] = Math.max(max[2], vertex.z());
				pose.transformPosition(vertex.x() * UNIT, vertex.y() * UNIT, vertex.z() * UNIT, point);
				face[i * 3] = point.x;
				face[i * 3 + 1] = point.y;
				face[i * 3 + 2] = point.z;
			}
			faces.add(face);
		}
		if (min[0] > max[0]) {
			return;
		}
		Vector3f[] corners = new Vector3f[8];
		for (int c = 0; c < 8; c++) {
			corners[c] = pose.transformPosition((c & 1) == 0 ? min[0] * UNIT : max[0] * UNIT, (c & 2) == 0 ? min[1] * UNIT : max[1] * UNIT,
					(c & 4) == 0 ? min[2] * UNIT : max[2] * UNIT, new Vector3f());
		}
		for (int[] edge : EDGES) {
			Vector3f a = corners[edge[0]];
			Vector3f b = corners[edge[1]];
			edges.add(new float[]{a.x, a.y, a.z, b.x, b.y, b.z});
		}
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || this.holograms.isEmpty()) {
			return;
		}
		ClientLevel level = mc.level;
		long now = System.currentTimeMillis();
		this.holograms.removeIf(hologram -> hologram.level() != level || now - hologram.born() >= hologram.life());
		if (this.holograms.isEmpty()) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		boolean seeThrough = this.throughWalls.get();
		MultiBufferSource buffers = WorldBuffers.get();
		VertexConsumer quads = buffers.getBuffer(seeThrough ? WorldRenderTypes.CHAMS : WorldRenderTypes.CHAMS_DEPTH);
		VertexConsumer lines = buffers.getBuffer(WorldRenderTypes.lines(seeThrough));
		PoseStack.Pose pose = WorldBuffers.pose();
		float width = this.lineWidth.get().floatValue();
		for (Hologram hologram : this.holograms) {
			float fade = 1.0F - (now - hologram.born()) / (float) hologram.life();
			int fill = faded(this.fillColor.get(), fade);
			int outline = faded(this.outlineColor.get(), fade);
			float ox = (float) (hologram.origin().x - camera.x);
			float oy = (float) (hologram.origin().y - camera.y);
			float oz = (float) (hologram.origin().z - camera.z);
			if (fill >>> 24 != 0) {
				for (float[] face : hologram.faces()) {
					for (int i = 0; i < 4; i++) {
						quads.addVertex(pose, face[i * 3] + ox, face[i * 3 + 1] + oy, face[i * 3 + 2] + oz).setColor(fill);
					}
				}
			}
			if (outline >>> 24 != 0) {
				for (float[] edge : hologram.edges()) {
					WorldLines.lineRelative(lines, pose, new Vec3(edge[0] + ox, edge[1] + oy, edge[2] + oz),
							new Vec3(edge[3] + ox, edge[4] + oy, edge[5] + oz), outline, width);
				}
			}
		}
	}

	private static int faded(int argb, float fade) {
		int alpha = Math.round((argb >>> 24) * Math.clamp(fade, 0.0F, 1.0F));
		return alpha << 24 | (argb & 0xFFFFFF);
	}

	private record Hologram(ClientLevel level, Vec3 origin, float[][] faces, float[][] edges, long born, long life) {
	}
}
