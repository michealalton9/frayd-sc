package com.dev.client.hook;

import com.dev.client.module.render.NoRender;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

public final class GuiHooks {
	private GuiHooks() {
	}

	public static boolean hideVignette() {
		return NoRender.hides(NoRender.Target.VIGNETTE);
	}

	public static boolean hideSpyglass() {
		return NoRender.hides(NoRender.Target.SPYGLASS_OVERLAY);
	}

	public static boolean hidePortal() {
		return NoRender.hides(NoRender.Target.PORTAL_OVERLAY);
	}

	public static boolean hideNausea() {
		return NoRender.hides(NoRender.Target.NAUSEA);
	}

	public static boolean hideTextureOverlay(GuiGraphics graphics, Identifier texture) {
		return NoRender.hides(NoRender.Target.PUMPKIN_OVERLAY) && !texture.getPath().contains("powder_snow");
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	public static Object contextualInfo(Object original) {
		Enum<?> state = (Enum<?>) original;
		if (NoRender.hides(NoRender.Target.EXP_BAR) && state.name().equals("EXPERIENCE")) {
			return Enum.valueOf((Class) state.getDeclaringClass(), "EMPTY");
		}
		return original;
	}
}
