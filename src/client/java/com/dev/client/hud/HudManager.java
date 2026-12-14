package com.dev.client.hud;

import com.dev.client.module.render.HandOutline;
import com.dev.Frayd;
import com.dev.client.FraydClient;
import com.dev.client.config.FraydConfig;
import com.dev.client.hud.component.CurrentCoordsHud;
import com.dev.client.hud.component.SpectatorListHud;
import com.dev.client.hud.component.FpsHud;
import com.dev.client.hud.component.LookDirectionHud;
import com.dev.client.hud.component.ModuleListHud;
import com.dev.client.hud.component.NetherCoordsHud;
import com.dev.client.hud.component.PingHud;
import com.dev.client.hud.component.PotionHud;
import com.dev.client.hud.component.SpeedHud;
import com.dev.client.hud.component.TpsHud;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.other.NoHack;
import com.dev.client.module.render.EntityEsp;
import com.dev.client.module.render.BaseFinder;
import com.dev.client.module.render.DonutFinder;
import com.dev.client.module.render.PlayerDiEsti;
import com.dev.client.module.render.SusChunks;
import com.dev.client.module.render.StructureEsp;
import com.dev.client.module.render.ItemHighlight;
import com.dev.client.module.render.Nametags;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.overlay.OverlayRenderer;
import com.dev.client.text.TextRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class HudManager {
	public static final int GAP = 2;
	private static final int RANDOM_TRIES = 200;
	private static final int SCAN_STEP = 4;
	private static final Random RANDOM = new Random();

	public static final List<HudComponent> COMPONENTS = List.of(
			new ModuleListHud(),
			new FpsHud(),
			new TpsHud(),
			new PingHud(),
			new SpeedHud(),
			new CurrentCoordsHud(),
			new NetherCoordsHud(),
			new LookDirectionHud(),
			new SpectatorListHud(),
			new PotionHud()
	);

	private HudManager() {
	}

	public static void register() {
		HudElementRegistry.addLast(Frayd.id("hud"), (graphics, deltaTracker) -> {
			Minecraft mc = Minecraft.getInstance();
			if (!FraydClient.isRunning() || mc.player == null || NoHack.isActive()) {
				return;
			}
			GuiGraphics target = OverlayRenderer.gui(graphics);
			if (!mc.options.hideGui) {
				ModuleManager.get(Nametags.class).render(target, mc);
				ModuleManager.get(EntityEsp.class).renderHealth(target, mc);
				ModuleManager.get(StructureEsp.class).renderHud(target, mc);
				ModuleManager.get(BaseFinder.class).renderHud(target, mc);
				ModuleManager.get(DonutFinder.class).renderHud(target, mc);
				ModuleManager.get(SusChunks.class).renderHud(target, mc);
				ModuleManager.get(PlayerDiEsti.class).renderHud(target, mc);
			}
			ItemHighlight.render(target);
			if (!mc.options.hideGui) {
				HandOutline.render(target);
			}
			if (mc.options.hideGui || mc.screen instanceof HudEditorScreen) {
				return;
			}
			ModuleManager.get(Overheat.class).renderHud(target, mc);
			ArmorHud.render(target, mc);
			render(target, layout(graphics.guiWidth(), graphics.guiHeight(), false));
			ToggleNotifications.renderPopup(target);
		});
	}

	public record Rect(int x, int y, int width, int height) {
		boolean overlaps(Rect other) {
			return this.x < other.x + other.width + GAP && other.x < this.x + this.width + GAP
					&& this.y < other.y + other.height + GAP && other.y < this.y + this.height + GAP;
		}

		public boolean contains(double px, double py) {
			return px >= this.x && px < this.x + this.width && py >= this.y && py < this.y + this.height;
		}
	}

	public record Placed(HudComponent component, List<HudComponent.Line> lines, Rect rect) {
	}

	public static List<Placed> layout(int screenWidth, int screenHeight, boolean editing) {
		TextRenderer text = TextRenderer.hud();
		double scale = HudSettings.HUD_SCALE.get();

		List<HudComponent> visible = new ArrayList<>();
		List<List<HudComponent.Line>> visibleLines = new ArrayList<>();
		for (HudComponent component : COMPONENTS) {
			if (!component.isEnabled()) {
				continue;
			}
			List<HudComponent.Line> lines = component.lines(text);
			if (lines.isEmpty()) {
				if (!editing) {
					continue;
				}
				lines = List.of(new HudComponent.Line(component.getName(), ""));
			}
			visible.add(component);
			visibleLines.add(lines);
		}

		int[] widths = new int[visible.size()];
		int[] heights = new int[visible.size()];
		for (int i = 0; i < visible.size(); i++) {
			int textWidth = visible.get(i).width(text, visibleLines.get(i));
			int textHeight = visible.get(i).height(text, visibleLines.get(i));
			widths[i] = (int) Math.ceil(textWidth * scale);
			heights[i] = (int) Math.ceil(textHeight * scale);
		}

		boolean placedNew = false;
		for (int i = 0; i < visible.size(); i++) {
			HudComponent component = visible.get(i);
			if (component.isPlaced()) {
				continue;
			}
			List<Rect> avoid = new ArrayList<>();
			for (int j = 0; j < visible.size(); j++) {
				if (j != i && visible.get(j).isPlaced()) {
					avoid.add(savedRect(visible.get(j), widths[j], heights[j], screenWidth, screenHeight));
				}
			}
			Rect spot = switch (component.initialPlacement()) {
				case TOP_LEFT -> nearestFree(new Rect(GAP, GAP, widths[i], heights[i]), avoid, screenWidth, screenHeight);
				case TOP_RIGHT -> nearestFree(new Rect(screenWidth - widths[i] - GAP, GAP, widths[i], heights[i]), avoid, screenWidth, screenHeight);
				case RANDOM -> randomFree(widths[i], heights[i], avoid, screenWidth, screenHeight);
			};
			setPosition(component, spot, screenWidth, screenHeight);
			placedNew = true;
		}
		if (placedNew) {
			FraydConfig.save();
		}

		List<Placed> result = new ArrayList<>();
		List<Rect> taken = new ArrayList<>();
		for (int i = 0; i < visible.size(); i++) {
			Rect desired = savedRect(visible.get(i), widths[i], heights[i], screenWidth, screenHeight);
			Rect rect = nearestFree(desired, taken, screenWidth, screenHeight);
			taken.add(rect);
			result.add(new Placed(visible.get(i), visibleLines.get(i), rect));
		}
		return result;
	}

	public static void render(GuiGraphics graphics, List<Placed> placed) {
		TextRenderer text = TextRenderer.hud();
		float scale = HudSettings.HUD_SCALE.get().floatValue();
		int screenCenter = graphics.guiWidth() / 2;

		for (Placed entry : placed) {
			Rect rect = entry.rect();
			int color = HudSettings.HUD_COLOR.get();
			boolean alignRight = rect.x() + rect.width() / 2 > screenCenter;
			int innerWidth = (int) Math.ceil(rect.width() / scale);

			graphics.pose().pushMatrix();
			graphics.pose().translate(rect.x(), rect.y());
			graphics.pose().scale(scale, scale);
			entry.component().draw(graphics, text, entry.lines(), innerWidth, alignRight, color);
			graphics.pose().popMatrix();
		}
	}

	public static void setPosition(HudComponent component, Rect rect, int screenWidth, int screenHeight) {
		int freeX = screenWidth - rect.width();
		int freeY = screenHeight - rect.height();
		component.setFractions(freeX > 0 ? rect.x() / (double) freeX : 0.0, freeY > 0 ? rect.y() / (double) freeY : 0.0);
	}

	public static Rect nearestFree(Rect desired, List<Rect> others, int screenWidth, int screenHeight) {
		Rect start = clamp(desired, screenWidth, screenHeight);
		if (isFree(start, others)) {
			return start;
		}

		List<Rect> candidates = new ArrayList<>();
		for (Rect other : others) {
			candidates.add(clamp(new Rect(other.x() - start.width() - GAP, start.y(), start.width(), start.height()), screenWidth, screenHeight));
			candidates.add(clamp(new Rect(other.x() + other.width() + GAP, start.y(), start.width(), start.height()), screenWidth, screenHeight));
			candidates.add(clamp(new Rect(start.x(), other.y() - start.height() - GAP, start.width(), start.height()), screenWidth, screenHeight));
			candidates.add(clamp(new Rect(start.x(), other.y() + other.height() + GAP, start.width(), start.height()), screenWidth, screenHeight));
		}
		Rect best = closestFree(candidates, start, others);
		if (best != null) {
			return best;
		}

		candidates.clear();
		for (int y = 0; y <= screenHeight - start.height(); y += SCAN_STEP) {
			for (int x = 0; x <= screenWidth - start.width(); x += SCAN_STEP) {
				candidates.add(new Rect(x, y, start.width(), start.height()));
			}
		}
		best = closestFree(candidates, start, others);
		return best != null ? best : start;
	}

	private static Rect randomFree(int width, int height, List<Rect> others, int screenWidth, int screenHeight) {
		int maxX = Math.max(0, screenWidth - width);
		int maxY = Math.max(0, screenHeight - height);
		for (int i = 0; i < RANDOM_TRIES; i++) {
			Rect candidate = new Rect(RANDOM.nextInt(maxX + 1), RANDOM.nextInt(maxY + 1), width, height);
			if (isFree(candidate, others)) {
				return candidate;
			}
		}
		return nearestFree(new Rect(maxX / 2, maxY / 2, width, height), others, screenWidth, screenHeight);
	}

	private static Rect closestFree(List<Rect> candidates, Rect target, List<Rect> others) {
		Rect best = null;
		long bestDistance = Long.MAX_VALUE;
		for (Rect candidate : candidates) {
			if (!isFree(candidate, others)) {
				continue;
			}
			long dx = candidate.x() - target.x();
			long dy = candidate.y() - target.y();
			long distance = dx * dx + dy * dy;
			if (distance < bestDistance) {
				best = candidate;
				bestDistance = distance;
			}
		}
		return best;
	}

	private static boolean isFree(Rect rect, List<Rect> others) {
		for (Rect other : others) {
			if (rect.overlaps(other)) {
				return false;
			}
		}
		return true;
	}

	private static Rect savedRect(HudComponent component, int width, int height, int screenWidth, int screenHeight) {
		int x = (int) Math.round(component.getFractionX() * Math.max(0, screenWidth - width));
		int y = (int) Math.round(component.getFractionY() * Math.max(0, screenHeight - height));
		return new Rect(x, y, width, height);
	}

	private static Rect clamp(Rect rect, int screenWidth, int screenHeight) {
		int x = Math.clamp(rect.x(), 0, Math.max(0, screenWidth - rect.width()));
		int y = Math.clamp(rect.y(), 0, Math.max(0, screenHeight - rect.height()));
		return new Rect(x, y, rect.width(), rect.height());
	}
}
