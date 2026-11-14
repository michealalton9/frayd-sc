package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.render.ItemLocator.ListMode;
import com.dev.client.module.render.PlayerEsp.Mode;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.EspListSetting;
import com.dev.client.setting.EspLook;
import com.dev.client.text.TextRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public class EntityEsp extends Module {
	private static final double HEALTH_LIFT = 0.35;
	private static final int HEALTH_BACKGROUND = 0x80000000;
	private static final double HEALTH_TEXT_SIZE = 0.025;
	private static final double HEALTH_MIN_SCALE = 0.25;
	private static final double HEALTH_MAX_SCALE = 1.0;

	private final EnumSetting<ListMode> listMode = register(new EnumSetting<>("List", ListMode.WHITELIST));
	private final EspListSetting<EntityType<?>> entities = register(new EspListSetting<>("Entities", BuiltInRegistries.ENTITY_TYPE,
			type -> type != EntityType.PLAYER, Set.of(), 0xFFFFFFFF, false));
	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.BOX));

	public EntityEsp() {
		super("EntityESP", Category.RENDER, "Highlights the mobs and entities you pick, through walls, each with its own look.");
		this.entities.whitelistWhen(() -> this.listMode.get() == ListMode.WHITELIST);
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		Mode mode = this.mode.get();
		boolean overlay = OverlayRenderer.isActive();
		boolean glow = mode == Mode.GLOW;
		boolean drawShapes = mode != Mode.GLOW || overlay;
		if (mode == Mode.GLOW) {
			mode = Mode.BOX;
		}

		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		MultiBufferSource buffers = WorldBuffers.get();
		VertexConsumer tracers = null;
		TracerStart start = null;

		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!isTarget(mc, entity)) {
				continue;
			}
			EspLook look = lookFor(entity);
			AABB box = entity.getBoundingBox().move(entity.getPosition(partialTick).subtract(entity.position()));
			if (look.tracer()) {
				if (tracers == null) {
					tracers = buffers.getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
					start = TracerStart.of(mc, false);
				}
				start.line(tracers, box.getCenter(), look.tracerColor(), look.tracerWidth());
			}
			if (!drawShapes) {
				continue;
			}
			boolean seeThrough = glow || look.throughWalls();
			VertexConsumer lines = buffers.getBuffer(seeThrough ? WorldRenderTypes.ENTITY_LINES : WorldRenderTypes.LINES);
			VertexConsumer quads = buffers.getBuffer(seeThrough ? WorldRenderTypes.ENTITY_QUADS : WorldRenderTypes.QUADS);
			int color = look.lineColor();
			float width = look.lineWidth();
			Vec3 right = EspShapes.sideways(box, camera);
			if (look.fill()) {
				if (mode == Mode.TWO_D) {
					EspShapes.frameFill(quads, pose, camera, box, right, look.fillColor());
				} else {
					WorldLines.filledBox(quads, pose, camera, box, look.fillColor());
				}
			}
			if (look.outline()) {
				switch (mode) {
					case BOX, FILLED -> WorldLines.box(lines, pose, camera, box, color, width);
					case TWO_D -> EspShapes.frame(lines, pose, camera, box, right, color, width);
					default -> {
					}
				}
			}
		}
	}

	public void renderHealth(GuiGraphics graphics, Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		TextRenderer text = TextRenderer.hud();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || !isTarget(mc, entity)) {
				continue;
			}
			EspLook look = lookFor(entity);
			if (!look.healthTag() || !look.throughWalls() && this.mode.get() != Mode.GLOW && !mc.player.hasLineOfSight(entity)) {
				continue;
			}
			Vec3 anchor = entity.getPosition(partialTick).add(0.0, entity.getBbHeight() + HEALTH_LIFT, 0.0);
			double[] screen = ScreenProjection.toGui(anchor);
			if (screen == null) {
				continue;
			}
			String label = "❤ " + (int) Math.ceil(living.getHealth() + living.getAbsorptionAmount()) + " / " + (int) Math.ceil(living.getMaxHealth());
			float size = (float) Mth.clamp(ScreenProjection.guiPerBlock(anchor) * HEALTH_TEXT_SIZE, HEALTH_MIN_SCALE, HEALTH_MAX_SCALE)
					* look.healthScale();
			int width = text.width(label);
			graphics.pose().pushMatrix();
			graphics.pose().translate((float) screen[0], (float) screen[1]);
			graphics.pose().scale(size, size);
			graphics.fill(-width / 2 - 2, -text.lineHeight() - 2, width / 2 + 2, 1, HEALTH_BACKGROUND);
			text.draw(graphics, label, -width / 2, -text.lineHeight(), PlayerVisuals.healthColor(living), true);
			graphics.pose().popMatrix();
		}
	}

	public Integer glowColor(Entity entity) {
		if (!isEnabled() || this.mode.get() != Mode.GLOW || OverlayRenderer.isActive()) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		return isTarget(mc, entity) ? lookFor(entity).lineColor() & 0xFFFFFF : null;
	}

	private EspLook lookFor(Entity entity) {
		return this.listMode.get() == ListMode.WHITELIST ? this.entities.look(entity.getType()) : this.entities.defaultLook();
	}

	private boolean isTarget(Minecraft mc, Entity entity) {
		if (entity instanceof Player || entity == mc.getCameraEntity() || !entity.isAlive()) {
			return false;
		}
		boolean listed = this.entities.isEnabled(entity.getType());
		if (this.listMode.get() == ListMode.WHITELIST ? !listed : listed) {
			return false;
		}
		if (entity.isInvisible() && !lookFor(entity).showInvisible()) {
			return false;
		}
		return PlayerVisuals.inView(mc, entity);
	}
}
