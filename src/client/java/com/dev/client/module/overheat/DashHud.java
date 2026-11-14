package com.dev.client.module.overheat;

import com.dev.Frayd;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

final class DashHud {
	private static final Identifier LINES = Frayd.id("textures/gui/overheat/dash_visuals.png");
	private static final int LINES_W = 1717;
	private static final int LINES_H = 916;

	private static final Identifier DIVER_FULL = Frayd.id("textures/gui/overheat/dash_ui_2.png");
	private static final Identifier DIVER_ONE = Frayd.id("textures/gui/overheat/dash_ui_1.png");
	private static final Identifier DIVER_NONE = Frayd.id("textures/gui/overheat/dash_ui_0.png");
	private static final int DIVER_SIZE = 1254;
	private static final float DIVER_X_FRAC = 0.15F;
	private static final float DIVER_Y_FRAC = 0.75F;
	private static final float DIVER_HEIGHT_FRAC = 0.24F;
	private static final float DIVER_NONE_SIZE_MULT = 0.95914F;
	private static final int DIVER_DIM_ALPHA = 128;

	private DashHud() {
	}

	static void renderLines(GuiGraphics graphics, OverheatFx fx, float fade) {
		float alpha = fx.dashOverlayAlpha() * fade;
		if (alpha <= 0.001F) {
			return;
		}
		float scale = fx.dashOverlayScale();
		int gw = graphics.guiWidth();
		int gh = graphics.guiHeight();
		int w = Math.round(gw * scale);
		int h = Math.round(gh * scale);
		int color = Math.round(alpha * 255.0F) << 24 | 0xFFFFFF;
		graphics.blit(RenderPipelines.GUI_TEXTURED, LINES, (gw - w) / 2, (gh - h) / 2, 0.0F, 0.0F, w, h, LINES_W, LINES_H, LINES_W, LINES_H, color);
	}

	static void renderDiver(GuiGraphics graphics, OverheatFx fx, OverheatMotion motion, float fade) {
		int fullColor = Math.round(fade * 255.0F) << 24 | 0xFFFFFF;
		int dimColor = Math.round(fade * DIVER_DIM_ALPHA) << 24 | 0xFFFFFF;
		int charges = motion.dashCharges();
		Identifier texture = charges >= 2 ? DIVER_FULL : charges == 1 ? DIVER_ONE : DIVER_NONE;
		int gw = graphics.guiWidth();
		int gh = graphics.guiHeight();
		int size = Math.round(gh * (charges == 0 ? DIVER_HEIGHT_FRAC * DIVER_NONE_SIZE_MULT : DIVER_HEIGHT_FRAC));
		int x = Math.round(gw * DIVER_X_FRAC - size / 2.0F);
		int y = Math.round(gh * DIVER_Y_FRAC - size / 2.0F);
		if (charges == 0) {
			x -= 1;
			y -= 1;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(fx.hudSwayX(), fx.hudSwayY());
		if (charges >= OverheatMotion.DASH_MAX_CHARGES) {
			blit(graphics, texture, x, y, size, fullColor);
		} else {
			int sweep = Math.round(size * motion.dashRechargeProgress());
			if (sweep > 0) {
				graphics.enableScissor(x, y, x + size, y + sweep);
				blit(graphics, texture, x, y, size, fullColor);
				graphics.disableScissor();
			}
			if (sweep < size) {
				graphics.enableScissor(x, y + sweep, x + size, y + size);
				blit(graphics, texture, x, y, size, dimColor);
				graphics.disableScissor();
			}
		}
		graphics.pose().popMatrix();
	}

	private static void blit(GuiGraphics graphics, Identifier texture, int x, int y, int size, int color) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, size, size, DIVER_SIZE, DIVER_SIZE, DIVER_SIZE, DIVER_SIZE, color);
	}
}
