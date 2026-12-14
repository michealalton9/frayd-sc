package com.dev.client.module.overheat;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix3x2f;

public record QuadsRenderState(Matrix3x2f pose, float[] points, int[] colors, ScreenRectangle bounds) implements GuiElementRenderState {
	@Override
	public void buildVertices(VertexConsumer consumer) {
		for (int i = 0; i < this.colors.length; i++) {
			int color = this.colors[i];
			for (int corner = 0; corner < 4; corner++) {
				int index = (i * 4 + corner) * 2;
				consumer.addVertexWith2DPose(this.pose, this.points[index], this.points[index + 1]).setColor(color);
			}
		}
	}

	@Override
	public RenderPipeline pipeline() {
		return RenderPipelines.GUI;
	}

	@Override
	public TextureSetup textureSetup() {
		return TextureSetup.noTexture();
	}

	@Override
	public ScreenRectangle scissorArea() {
		return null;
	}
}
