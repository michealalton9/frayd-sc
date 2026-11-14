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
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BlockSelection extends Module {
	private static final double FILL_INFLATE = 0.002;

	private final ColorSetting fillColor = register(new ColorSetting("Fill Color", 0xFFCBA6F7));
	private final ColorSetting outlineColor = register(new ColorSetting("Outline Color", 0xFFCBA6F7));
	private final NumberSetting opacity = register(new NumberSetting("Opacity", 25, 0, 100, 5, "%"));
	private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", false));
	private final NumberSetting rainbowSpeed = register(new NumberSetting("Rainbow Speed", 1, 0.1, 5, 0.1, "x"));

	public BlockSelection() {
		super("BlockSelection", Category.RENDER, "A cleaner, customisable highlight on the block you're looking at.");
		this.fillColor.visibleWhen(() -> !this.rainbow.get());
		this.outlineColor.visibleWhen(() -> !this.rainbow.get());
		this.rainbowSpeed.visibleWhen(this.rainbow::get);
	}

	public boolean replacesOutline() {
		return isEnabled();
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || mc.level == null || !Access.shouldRenderBlockOutline(mc.gameRenderer)
				|| !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
			return;
		}
		BlockPos pos = hit.getBlockPos();
		BlockState state = mc.level.getBlockState(pos);
		if (state.isAir() || !mc.level.getWorldBorder().isWithinBounds(pos)) {
			return;
		}
		VoxelShape shape = state.getShape(mc.level, pos, CollisionContext.of(mc.gameRenderer.getMainCamera().entity()));
		if (shape.isEmpty()) {
			return;
		}

		int outline = this.rainbow.get() ? PlayerVisuals.rainbow(this.rainbowSpeed.get()) : this.outlineColor.get();
		int fill = this.rainbow.get() ? outline : this.fillColor.get();
		fill = ARGB.multiplyAlpha(fill, (float) (this.opacity.get() / 100.0));
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();

		if (ARGB.alpha(fill) > 0) {
			VertexConsumer quads = WorldBuffers.get().getBuffer(WorldRenderTypes.QUADS);
			for (AABB box : shape.toAabbs()) {
				WorldLines.filledBox(quads, pose, camera, box.move(pos).inflate(FILL_INFLATE), fill);
			}
		}
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES);
		shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> WorldLines.line(lines, pose, camera,
				new Vec3(pos.getX() + x1, pos.getY() + y1, pos.getZ() + z1),
				new Vec3(pos.getX() + x2, pos.getY() + y2, pos.getZ() + z2), outline));
	}
}
