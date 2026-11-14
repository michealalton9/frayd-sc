package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class PlayerTracer extends Module {
	private static final float FAR_OPACITY = 0.25F;

	private final EnumSetting<Origin> from = register(new EnumSetting<>("From", Origin.CROSSHAIR));
	private final EnumSetting<TargetPoint> to = register(new EnumSetting<>("To", TargetPoint.BODY));
	private final EnumSetting<PlayerColorMode> colorMode = register(new EnumSetting<>("Color Mode", PlayerColorMode.STATIC));
	private final ColorSetting color = register(new ColorSetting("Color", 0xFFCBA6F7));
	private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", false));
	private final NumberSetting rainbowSpeed = register(new NumberSetting("Rainbow Speed", 1, 0.1, 5, 0.1, "x"));
	private final BooleanSetting fade = register(new BooleanSetting("Fade With Distance", true));
	private final NumberSetting lineWidth = register(new NumberSetting("Line Width", 1.5, 0.5, 5, 0.5, ""));
	private final BooleanSetting showInvisible = register(new BooleanSetting("Show Invisible", false));
	private final BooleanSetting ignoreBots = register(new BooleanSetting("Ignore Bots", true));

	public PlayerTracer() {
		super("PlayerTracer", Category.RENDER, "Draws a line from your crosshair to every player.");
		this.colorMode.visibleWhen(() -> !this.rainbow.get());
		this.color.visibleWhen(() -> !this.rainbow.get() && this.colorMode.get() == PlayerColorMode.STATIC);
		this.rainbowSpeed.visibleWhen(this.rainbow::get);
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		TracerStart start = TracerStart.of(mc, this.from.get() == Origin.BOTTOM);
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		float width = this.lineWidth.get().floatValue();

		for (AbstractClientPlayer player : PlayerVisuals.targets(mc, this.showInvisible.get(), this.ignoreBots.get())) {
			int color = PlayerVisuals.color(this.colorMode.get(), this.color.get(), this.rainbow.get(), this.rainbowSpeed.get(), mc, player);
			if (this.fade.get()) {
				float far = (float) Mth.clamp(player.distanceTo(mc.player) / PlayerVisuals.FAR_DISTANCE, 0.0, 1.0);
				color = ARGB.multiplyAlpha(color, Mth.lerp(far, 1.0F, FAR_OPACITY));
			}
			start.line(lines, target(player, partialTick), color, width);
		}
	}

	private Vec3 target(Player player, float partialTick) {
		return switch (this.to.get()) {
			case HEAD -> player.getEyePosition(partialTick);
			case BODY, FEET -> {
				AABB box = player.getBoundingBox().move(player.getPosition(partialTick).subtract(player.position()));
				yield new Vec3((box.minX + box.maxX) / 2.0, this.to.get() == TargetPoint.FEET ? box.minY : (box.minY + box.maxY) / 2.0,
						(box.minZ + box.maxZ) / 2.0);
			}
		};
	}

	public enum Origin {
		CROSSHAIR("Crosshair"),
		BOTTOM("Bottom of Screen");

		private final String label;

		Origin(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum TargetPoint {
		HEAD("Head"),
		BODY("Body"),
		FEET("Feet");

		private final String label;

		TargetPoint(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
