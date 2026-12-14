package com.dev.client.hud.component;

import com.dev.client.hud.HudComponent;
import com.dev.client.hud.HudSettings;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class PotionHud extends HudComponent {
	private static final int ICON = 18;
	private static final int ICON_GAP = 3;
	private static final int ENTRY_GAP = 2;
	private static final Comparator<MobEffectInstance> ORDER = Comparator
			.comparing((MobEffectInstance effect) -> !effect.isInfiniteDuration())
			.thenComparingInt(effect -> -effect.getDuration())
			.thenComparing(effect -> effect.getEffect().value().getDisplayName().getString());

	private List<Entry> shown = List.of();

	public PotionHud() {
		super("potions", HudSettings.POTION_HUD);
	}

	@Override
	public List<Line> lines(TextRenderer text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			this.shown = List.of();
			return List.of();
		}
		float tickRate = mc.level.tickRateManager().tickrate();
		List<Entry> entries = new ArrayList<>();
		mc.player.getActiveEffects().stream()
				.filter(MobEffectInstance::showIcon)
				.sorted(ORDER)
				.forEach(effect -> entries.add(new Entry(effect, name(effect), MobEffectUtil.formatDuration(effect, 1.0F, tickRate).getString())));
		this.shown = entries;
		return entries.stream().map(entry -> new Line(entry.name(), entry.time())).toList();
	}

	@Override
	public int width(TextRenderer text, List<Line> lines) {
		if (this.shown.isEmpty()) {
			return super.width(text, lines);
		}
		int textWidth = this.shown.stream().mapToInt(entry -> Math.max(text.width(entry.name()), text.width(entry.time()))).max().orElse(0);
		return ICON + ICON_GAP + textWidth;
	}

	@Override
	public int height(TextRenderer text, List<Line> lines) {
		if (this.shown.isEmpty()) {
			return super.height(text, lines);
		}
		return this.shown.size() * (entryHeight(text) + ENTRY_GAP) - ENTRY_GAP;
	}

	@Override
	public void draw(GuiGraphics graphics, TextRenderer text, List<Line> lines, int innerWidth, boolean alignRight, int color) {
		if (this.shown.isEmpty()) {
			super.draw(graphics, text, lines, innerWidth, alignRight, color);
			return;
		}
		int entryHeight = entryHeight(text);
		int textHeight = text.lineHeight() * 2 + LINE_SPACING;
		int y = 0;
		for (Entry entry : this.shown) {
			int iconX = alignRight ? innerWidth - ICON : 0;
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Gui.getMobEffectSprite(entry.effect().getEffect()),
					iconX, y + (entryHeight - ICON) / 2, ICON, ICON);
			int textY = y + (entryHeight - textHeight) / 2;
			int nameX = alignRight ? innerWidth - ICON - ICON_GAP - text.width(entry.name()) : ICON + ICON_GAP;
			int timeX = alignRight ? innerWidth - ICON - ICON_GAP - text.width(entry.time()) : ICON + ICON_GAP;
			text.draw(graphics, entry.name(), nameX, textY, 0xFF000000 | entry.effect().getEffect().value().getColor(), true);
			text.draw(graphics, entry.time(), timeX, textY + text.lineHeight() + LINE_SPACING, color, true);
			y += entryHeight + ENTRY_GAP;
		}
	}

	private static int entryHeight(TextRenderer text) {
		return Math.max(ICON, text.lineHeight() * 2 + LINE_SPACING);
	}

	private static String name(MobEffectInstance effect) {
		Component name = effect.getEffect().value().getDisplayName();
		int level = effect.getAmplifier() + 1;
		if (level >= 2 && level <= 10) {
			name = name.copy().append(" ").append(Component.translatable("enchantment.level." + level));
		} else if (level > 10) {
			name = name.copy().append(" " + level);
		}
		return name.getString();
	}

	private record Entry(MobEffectInstance effect, String name, String time) {
	}
}
