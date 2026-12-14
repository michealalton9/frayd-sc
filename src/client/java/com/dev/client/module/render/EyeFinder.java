package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class EyeFinder extends Module {
	private static final double LOOK_RANGE = 64.0;
	private static final double LOOK_TOLERANCE = 0.1;

	private final NumberSetting length = register(new NumberSetting("Length", 6, 1, 20, 0.5, " blocks"));
	private final NumberSetting lineWidth = register(new NumberSetting("Line Width", 2, 0.5, 5, 0.5, ""));
	private final ColorSetting color = register(new ColorSetting("Color", 0xFFCBA6F7));
	private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", false));
	private final NumberSetting rainbowSpeed = register(new NumberSetting("Rainbow Speed", 1, 0.1, 5, 0.1, "x"));
	private final BooleanSetting stopAtBlocks = register(new BooleanSetting("Stop At Blocks", true));
	private final BooleanSetting highlight = register(new BooleanSetting("Looking At You", true));
	private final ColorSetting lookingColor = register(new ColorSetting("Looking Color", 0xFFF38BA8));

	public EyeFinder() {
		super("EyeFinder", Category.RENDER, "Shows where other players are looking.");
		this.color.visibleWhen(() -> !this.rainbow.get());
		this.rainbowSpeed.visibleWhen(this.rainbow::get);
		this.lookingColor.visibleWhen(this.highlight::get);
	}

	public void render(Minecraft mc) {
		ClientLevel level = mc.level;
		if (!isEnabled() || level == null || mc.player == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES);
		int color = this.rainbow.get() ? PlayerVisuals.rainbow(this.rainbowSpeed.get()) : this.color.get();
		double length = this.length.get();
		float width = this.lineWidth.get().floatValue();

		for (AbstractClientPlayer player : level.players()) {
			if (player == mc.player || player.isSpectator()) {
				continue;
			}
			Vec3 eye = player.getEyePosition(partialTick);
			Vec3 look = player.getViewVector(partialTick);
			Vec3 end = eye.add(look.scale(length));
			if (this.stopAtBlocks.get()) {
				end = blockHit(level, player, eye, end);
			}
			boolean atYou = this.highlight.get() && isLookingAt(level, player, eye, look, mc.player, partialTick);
			WorldLines.line(lines, pose, camera, eye, end, atYou ? this.lookingColor.get() : color, width);
		}
	}

	private static Vec3 blockHit(ClientLevel level, Player viewer, Vec3 from, Vec3 to) {
		BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, viewer));
		return hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
	}
    // bum player eye finder
	private static boolean isLookingAt(ClientLevel level, Player viewer, Vec3 eye, Vec3 look, Player target, float partialTick) {
		AABB box = target.getBoundingBox().move(target.getPosition(partialTick).subtract(target.position())).inflate(LOOK_TOLERANCE);
		return box.clip(eye, eye.add(look.scale(LOOK_RANGE)))
				.filter(hit -> level.clip(new ClipContext(eye, hit, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.MISS)
				.isPresent();
	}
}
