package com.dev.client.hud;

import com.dev.client.FraydClient;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.debug.DebugEntryBiome;
import net.minecraft.client.gui.components.debug.DebugEntryChunkGeneration;
import net.minecraft.client.gui.components.debug.DebugEntryHeightmap;
import net.minecraft.client.gui.components.debug.DebugEntryLookingAtBlock;
import net.minecraft.client.gui.components.debug.DebugEntryLookingAtEntity;
import net.minecraft.client.gui.components.debug.DebugEntryLookingAtFluid;
import net.minecraft.client.gui.components.debug.DebugEntryPosition;
import net.minecraft.client.gui.components.debug.DebugEntrySectionPosition;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.resources.Identifier;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public final class CoordinateBlur {
	private static final Set<String> HIDDEN = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final int LABEL_LIMIT = 30;
	private static final int CELL = 12;
	private static final int OUTER = 0x40B4B8C4;
	private static final int INNER = 0x60C8CCD6;
	private static final int SMUDGE = 0x40FFFFFF;

	private CoordinateBlur() {
	}

	public static boolean active() {
		return FraydClient.isRunning() && HudSettings.HIDE_COORDINATES.get();
	}

	public static void startFrame() {
		HIDDEN.clear();
	}

	public static void display(DebugScreenEntry entry, DebugScreenDisplayer displayer, net.minecraft.world.level.Level level,
			net.minecraft.world.level.chunk.LevelChunk client, net.minecraft.world.level.chunk.LevelChunk server) {
		if (!active()) {
			entry.display(displayer, level, client, server);
			return;
		}
		if (fullyHidden(entry)) {
			entry.display(new Marker(displayer, false), level, client, server);
		} else if (numbersHidden(entry)) {
			entry.display(new Marker(displayer, true), level, client, server);
		} else {
			entry.display(displayer, level, client, server);
		}
	}

	private static boolean fullyHidden(DebugScreenEntry entry) {
		return entry instanceof DebugEntryPosition || entry instanceof DebugEntrySectionPosition || entry instanceof DebugEntryBiome
				|| entry instanceof DebugEntryHeightmap || entry instanceof DebugEntryChunkGeneration;
	}

	private static boolean numbersHidden(DebugScreenEntry entry) {
		return entry instanceof DebugEntryLookingAtBlock || entry instanceof DebugEntryLookingAtFluid || entry instanceof DebugEntryLookingAtEntity;
	}

	public static void drawLine(GuiGraphics graphics, Font font, String text, int x, int y, int color, boolean shadow) {
		if (!active() || !HIDDEN.contains(text)) {
			graphics.drawString(font, text, x, y, color, shadow);
			return;
		}
		int colon = text.indexOf(": ");
		String label = colon >= 0 && colon < LABEL_LIMIT ? text.substring(0, colon + 2) : "";
		if (!label.isEmpty()) {
			graphics.drawString(font, label, x, y, color, shadow);
		}
		int start = x + font.width(label);
		bar(graphics, start, y, font.width(text) - font.width(label));
	}

	private static void bar(GuiGraphics graphics, int x, int y, int textWidth) {
		int width = Math.max(CELL, (textWidth + CELL - 1) / CELL * CELL);
		graphics.fill(x - 1, y - 1, x + width + 1, y + 9, OUTER);
		graphics.fill(x, y, x + width, y + 8, INNER);
		for (int i = 0; i + 3 <= width; i += 4) {
			int height = 3 + (i * 7 + 3) % 4;
			int top = y + (8 - height) / 2;
			graphics.fill(x + i, top, x + i + 3, top + height, SMUDGE);
		}
	}

	private static String mark(String line, boolean numbersOnly) {
		if (line != null && (!numbersOnly || line.chars().anyMatch(Character::isDigit))) {
			HIDDEN.add(line);
		}
		return line;
	}

	private record Marker(DebugScreenDisplayer target, boolean numbersOnly) implements DebugScreenDisplayer {
		@Override
		public void addPriorityLine(String line) {
			this.target.addPriorityLine(mark(line, this.numbersOnly));
		}

		@Override
		public void addLine(String line) {
			this.target.addLine(mark(line, this.numbersOnly));
		}

		@Override
		public void addToGroup(Identifier group, Collection<String> lines) {
			lines.forEach(line -> mark(line, this.numbersOnly));
			this.target.addToGroup(group, lines);
		}

		@Override
		public void addToGroup(Identifier group, String line) {
			this.target.addToGroup(group, mark(line, this.numbersOnly));
		}
	}
}
