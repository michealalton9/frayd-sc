package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class PlayerEsp extends Module {
	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.BOX));
	private final NumberSetting fillOpacity = register(new NumberSetting("Fill Opacity", 25, 5, 100, 5, "%"));
	private final BooleanSetting throughWalls = register(new BooleanSetting("Through Walls", true));
	private final EnumSetting<PlayerColorMode> colorMode = register(new EnumSetting<>("Color Mode", PlayerColorMode.STATIC));
	private final ColorSetting color = register(new ColorSetting("Color", 0xFFCBA6F7));
	private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", false));
	private final NumberSetting rainbowSpeed = register(new NumberSetting("Rainbow Speed", 1, 0.1, 5, 0.1, "x"));
	private final BooleanSetting healthBar = register(new BooleanSetting("Health Bar", false));
	private final BooleanSetting showInvisible = register(new BooleanSetting("Show Invisible", false));
	private final BooleanSetting ignoreBots = register(new BooleanSetting("Ignore Bots", true));

	public PlayerEsp() {
		super("PlayerESP", Category.RENDER, "Highlights other players, through walls.");
		this.fillOpacity.visibleWhen(() -> this.mode.get() == Mode.FILLED);
		this.throughWalls.visibleWhen(() -> this.mode.get() != Mode.GLOW);
		this.colorMode.visibleWhen(() -> !this.rainbow.get());
		this.color.visibleWhen(() -> !this.rainbow.get() && this.colorMode.get() == PlayerColorMode.STATIC);
		this.rainbowSpeed.visibleWhen(this.rainbow::get);
		this.healthBar.visibleWhen(() -> this.mode.get() != Mode.GLOW);
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		Mode mode = this.mode.get();
		boolean overlay = OverlayRenderer.isActive();
		if (mode == Mode.GLOW && !overlay) {
			return;
		}
		boolean seeThrough = mode == Mode.GLOW || this.throughWalls.get();
		if (mode == Mode.GLOW) {
			mode = Mode.BOX;
		}

		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		MultiBufferSource buffers = WorldBuffers.get();
		VertexConsumer lines = buffers.getBuffer(WorldRenderTypes.lines(seeThrough));
		boolean healthBar = this.healthBar.get() && this.mode.get() != Mode.GLOW;
		VertexConsumer quads = mode == Mode.FILLED || healthBar ? buffers.getBuffer(WorldRenderTypes.quads(seeThrough)) : null;

		for (AbstractClientPlayer player : PlayerVisuals.targets(mc, this.showInvisible.get(), this.ignoreBots.get())) {
			AABB box = player.getBoundingBox().move(player.getPosition(partialTick).subtract(player.position()));
			int color = colorFor(mc, player);
			Vec3 right = EspShapes.sideways(box, camera);
			switch (mode) {
				case BOX -> WorldLines.box(lines, pose, camera, box, color);
				case FILLED -> {
					WorldLines.filledBox(quads, pose, camera, box, ARGB.multiplyAlpha(color, (float) (this.fillOpacity.get() / 100.0)));
					WorldLines.box(lines, pose, camera, box, color);
				}
				case TWO_D -> EspShapes.frame(lines, pose, camera, box, right, color);
				default -> {
				}
			}
			if (healthBar) {
				EspShapes.healthBar(quads, pose, camera, box, right, mode == Mode.TWO_D, PlayerVisuals.health(player), PlayerVisuals.healthColor(player));
			}
		}
	}

	public Integer glowColor(Entity entity) {
		if (!isEnabled() || this.mode.get() != Mode.GLOW || OverlayRenderer.isActive() || !(entity instanceof Player player)) {
			return null;
		}
		Minecraft mc = Minecraft.getInstance();
		if (!PlayerVisuals.isTarget(mc, player, this.showInvisible.get(), this.ignoreBots.get())) {
			return null;
		}
		return colorFor(mc, player);
	}

	private int colorFor(Minecraft mc, Player player) {
		return PlayerVisuals.color(this.colorMode.get(), this.color.get(), this.rainbow.get(), this.rainbowSpeed.get(), mc, player);
	}

	public enum Mode {
		BOX("Box"),
		FILLED("Filled"),
		TWO_D("2D"),
		GLOW("Glow");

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
