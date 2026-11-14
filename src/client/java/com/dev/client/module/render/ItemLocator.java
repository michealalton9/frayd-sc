package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.ItemListSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

public class ItemLocator extends Module {
	private static final double BEAM_HEIGHT_ABOVE = 2.0;
	private static final double TRACER_HEIGHT = 0.25;
	private static final float TRACER_WIDTH = 1.5F;
	private static final int BRIGHT_BLUE = 0xFF00AAFF;

	private final EnumSetting<ListMode> listMode = register(new EnumSetting<>("Mode", ListMode.WHITELIST));
	private final ItemListSetting items = register(new ItemListSetting("Items"));
	private final NumberSetting radius = register(new NumberSetting("Radius", 64, 8, 256, 8, " blocks"));
	private final ColorSetting beamColor = register(new ColorSetting("Beam Color", BRIGHT_BLUE));
	private final BooleanSetting tracer = register(new BooleanSetting("Tracer", true));
	private final ColorSetting tracerColor = register(new ColorSetting("Tracer Color", BRIGHT_BLUE));
	private final EnumSetting<Highlight> highlight = register(new EnumSetting<>("Highlight", Highlight.NONE));
	private final ColorSetting highlightColor = register(new ColorSetting("Highlight Color", BRIGHT_BLUE));
	private final NumberSetting outlineThickness = register(new NumberSetting("Outline Thickness", 1.5, 0.5, 5, 0.5, ""));

	public ItemLocator() {
		super("ItemLocator", Category.RENDER, "Marks dropped items with a beacon beam so they're easy to find.");
		this.tracerColor.visibleWhen(this.tracer::get);
		this.highlightColor.visibleWhen(() -> this.highlight.get() != Highlight.NONE);
		this.outlineThickness.visibleWhen(() -> this.highlight.get() == Highlight.OUTLINE);
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		double radiusSqr = this.radius.get() * this.radius.get();
		MultiBufferSource buffers = null;
		VertexConsumer lines = null;
		TracerStart start = null;

		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof ItemEntity item) || item.distanceToSqr(mc.player) > radiusSqr || !matches(item)) {
				continue;
			}
			if (buffers == null) {
				buffers = WorldBuffers.get();
			}
			Vec3 position = item.getPosition(partialTick);
			BeaconBeam.draw(mc, buffers, camera, position.add(0.0, BEAM_HEIGHT_ABOVE, 0.0), this.beamColor.get(), partialTick);
			if (this.tracer.get()) {
				if (start == null) {
					start = TracerStart.of(mc, false);
					lines = buffers.getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
				}
				start.line(lines, position.add(0.0, TRACER_HEIGHT, 0.0), this.tracerColor.get(), TRACER_WIDTH);
			}
		}
	}

	public boolean highlights(ItemEntity item) {
		Minecraft mc = Minecraft.getInstance();
		return isEnabled() && this.highlight.get() != Highlight.NONE && mc.player != null
				&& item.distanceToSqr(mc.player) <= this.radius.get() * this.radius.get() && matches(item);
	}

	public void flushHighlight(Minecraft mc) {
		ItemHighlight.flush(mc, this.highlightColor.get(), this.outlineThickness.get().floatValue(), this.highlight.get() == Highlight.GLOW);
	}

	private boolean matches(ItemEntity entity) {
		boolean listed = this.items.contains(entity.getItem().getItem());
		return this.listMode.get() == ListMode.WHITELIST ? listed : !listed;
	}

	public enum Highlight {
		NONE("None"),
		OUTLINE("Outline"),
		GLOW("Glow");

		private final String label;

		Highlight(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum ListMode {
		WHITELIST("Whitelist"),
		BLACKLIST("Blacklist");

		private final String label;

		ListMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
