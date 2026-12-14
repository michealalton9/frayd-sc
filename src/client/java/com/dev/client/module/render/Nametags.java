package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class Nametags extends Module {
	private static final int RED = 0xFFFF1919;
	private static final int AMBER = 0xFFFF6919;
	private static final int GREEN = 0xFF19FC19;
	private static final int ITEM_SIZE = 16;
	private static final int ITEM_GAP = 2;
	private static final int PADDING = 1;
	private static final double GRADIENT_DISTANCE = 60.0;

	private final HeaderSetting generalHeader = register(new HeaderSetting("General"));
	private final BooleanSetting players = register(new BooleanSetting("Players", true));
	private final BooleanSetting droppedItems = register(new BooleanSetting("Dropped Items", true));
	private final NumberSetting scale = register(new NumberSetting("Scale", 1.1, 0.1, 3, 0.1, "x"));
	private final BooleanSetting culling = register(new BooleanSetting("Culling", false));
	private final NumberSetting cullingRange = register(new NumberSetting("Culling Range", 20, 0, 200, 1, " blocks"));
	private final NumberSetting cullingCount = register(new NumberSetting("Culling Count", 50, 1, 100, 1, ""));

	private final HeaderSetting playersHeader = register(new HeaderSetting("Player Tags"));
	private final BooleanSetting health = register(new BooleanSetting("Health", true));
	private final BooleanSetting displayName = register(new BooleanSetting("Use Display Name", false));
	private final BooleanSetting gameMode = register(new BooleanSetting("Gamemode", false));
	private final BooleanSetting distance = register(new BooleanSetting("Distance", false));
	private final BooleanSetting ping = register(new BooleanSetting("Ping", true));
	private final BooleanSetting items = register(new BooleanSetting("Items", true));
	private final NumberSetting itemSpacing = register(new NumberSetting("Item Spacing", 2, 0, 10, 0.5, ""));
	private final BooleanSetting ignoreEmpty = register(new BooleanSetting("Ignore Empty Slots", true));

	private final HeaderSetting renderHeader = register(new HeaderSetting("Render"));
	private final ColorSetting background = register(new ColorSetting("Background Color", 0x4B000000));
	private final ColorSetting nameColor = register(new ColorSetting("Name Color", 0xFFFFFFFF));
	private final ColorSetting pingColor = register(new ColorSetting("Ping Color", 0xFF14AAAA));
	private final ColorSetting gameModeColor = register(new ColorSetting("Gamemode Color", 0xFFE8B923));
	private final EnumSetting<DistanceColorMode> distanceColorMode = register(new EnumSetting<>("Distance Color Mode", DistanceColorMode.GRADIENT));
	private final ColorSetting distanceColor = register(new ColorSetting("Distance Color", 0xFF969696));

	public Nametags() {
		super("Nametags", Category.RENDER, "Bigger, clearer nametags with health, ping and gear.");
		this.cullingRange.visibleWhen(this.culling::get);
		this.cullingCount.visibleWhen(this.culling::get);
		this.itemSpacing.visibleWhen(this.items::get);
		this.ignoreEmpty.visibleWhen(this.items::get);
		this.pingColor.visibleWhen(this.ping::get);
		this.gameModeColor.visibleWhen(this.gameMode::get);
		this.distanceColorMode.visibleWhen(this.distance::get);
		this.distanceColor.visibleWhen(() -> this.distance.get() && this.distanceColorMode.get() == DistanceColorMode.FLAT);
	}

	public boolean hidesVanillaPlayerTags() {
		return isEnabled() && this.players.get();
	}

	public void render(GuiGraphics graphics, Minecraft mc) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = ScreenProjection.camera();
		List<Entity> entities = new ArrayList<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			boolean shown = entity instanceof Player ? this.players.get() && entity != mc.player
					: entity instanceof ItemEntity && this.droppedItems.get();
			if (shown && (!this.culling.get() || entity.position().distanceToSqr(camera) <= this.cullingRange.get() * this.cullingRange.get())) {
				entities.add(entity);
			}
		}
		entities.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(camera)));
		int count = this.culling.get() ? Math.min(entities.size(), this.cullingCount.get().intValue()) : entities.size();

		TextRenderer text = TextRenderer.hud();
		for (int i = count - 1; i >= 0; i--) {
			Entity entity = entities.get(i);
			Vec3 anchor = entity.getPosition(partialTick).add(0.0, entity.getEyeHeight(entity.getPose()) + (entity instanceof ItemEntity ? 0.2 : 0.5), 0.0);
			double[] screen = ScreenProjection.toGui(anchor);
			if (screen == null) {
				continue;
			}
			float size = (float) (this.scale.get() * Mth.clamp(1.0 - camera.distanceTo(anchor) * 0.01, 0.5, Double.MAX_VALUE));
			graphics.pose().pushMatrix();
			graphics.pose().translate((float) screen[0], (float) screen[1]);
			graphics.pose().scale(size, size);
			if (entity instanceof Player player) {
				renderPlayer(graphics, text, mc, player, camera);
			} else if (entity instanceof ItemEntity item) {
				renderItem(graphics, text, item.getItem());
			}
			graphics.pose().popMatrix();
		}
	}

	private void renderPlayer(GuiGraphics graphics, TextRenderer text, Minecraft mc, Player player, Vec3 camera) {
		PlayerInfo info = playerInfo(mc, player);
		List<Part> parts = new ArrayList<>();
		if (this.gameMode.get()) {
			GameType mode = info != null ? info.getGameMode() : null;
			String label = mode == null ? "BOT" : switch (mode) {
				case SPECTATOR -> "Sp";
				case SURVIVAL -> "S";
				case CREATIVE -> "C";
				case ADVENTURE -> "A";
			};
			parts.add(new Part("[" + label + "] ", this.gameModeColor.get()));
		}
		String name = this.displayName.get() ? player.getDisplayName().getString() : player.getName().getString();
		int team = player.getTeamColor() & 0xFFFFFF;
		parts.add(new Part(name, team != 0xFFFFFF ? 0xFF000000 | team : this.nameColor.get()));
		if (this.health.get()) {
			float absorption = player.getAbsorptionAmount();
			int hp = Math.round(player.getHealth() + absorption);
			double fraction = hp / (player.getMaxHealth() + absorption);
			parts.add(new Part(" " + hp, fraction <= 0.333 ? RED : fraction <= 0.666 ? AMBER : GREEN));
		}
		if (this.ping.get()) {
			parts.add(new Part(" [" + (info != null ? info.getLatency() : 0) + "ms]", this.pingColor.get()));
		}
		if (this.distance.get()) {
			double blocks = camera.distanceTo(player.getEyePosition());
			int color = this.distanceColorMode.get() == DistanceColorMode.FLAT ? this.distanceColor.get() : gradient(blocks);
			parts.add(new Part(" " + Math.round(blocks * 10.0) / 10.0 + "m", color));
		}
		int textHeight = drawLine(graphics, text, parts);

		if (this.items.get()) {
			ItemStack[] stacks = {player.getMainHandItem(), player.getOffhandItem(), player.getItemBySlot(EquipmentSlot.HEAD),
					player.getItemBySlot(EquipmentSlot.CHEST), player.getItemBySlot(EquipmentSlot.LEGS), player.getItemBySlot(EquipmentSlot.FEET)};
			double slot = ITEM_SIZE + this.itemSpacing.get();
			double total = 0.0;
			boolean any = false;
			for (ItemStack stack : stacks) {
				if (!this.ignoreEmpty.get() || !stack.isEmpty()) {
					total += slot;
				}
				any |= !stack.isEmpty();
			}
			if (!any) {
				return;
			}
			double x = -total / 2.0;
			int y = -textHeight - PADDING - ITEM_GAP - ITEM_SIZE;
			for (ItemStack stack : stacks) {
				if (this.ignoreEmpty.get() && stack.isEmpty()) {
					continue;
				}
				int itemX = (int) Math.round(x + this.itemSpacing.get() / 2.0);
				graphics.renderItem(stack, itemX, y);
				graphics.renderItemDecorations(mc.font, stack, itemX, y);
				x += slot;
			}
		}
	}

	private void renderItem(GuiGraphics graphics, TextRenderer text, ItemStack stack) {
		if (!stack.isEmpty()) {
			String name = stack.getHoverName().getString();
			if (stack.getCount() > 1) {
				name += " (" + stack.getCount() + ")";
			}
			drawLine(graphics, text, List.of(new Part(name, this.nameColor.get())));
		}
	}

	private int drawLine(GuiGraphics graphics, TextRenderer text, List<Part> parts) {
		int width = parts.stream().mapToInt(part -> text.width(part.text())).sum();
		int height = text.lineHeight();
		int x = -width / 2;
		graphics.fill(x - PADDING, -height - PADDING, x + width + PADDING, PADDING, this.background.get());
		for (Part part : parts) {
			text.draw(graphics, part.text(), x, -height + 1, part.color(), true);
			x += text.width(part.text());
		}
		return height;
	}

	private static PlayerInfo playerInfo(Minecraft mc, Player player) {
		ClientPacketListener connection = mc.getConnection();
		return connection == null ? null : connection.getPlayerInfo(player.getUUID());
	}

	private static int gradient(double blocks) {
		double percent = blocks / GRADIENT_DISTANCE;
		if (percent < 0.0 || percent > 1.0) {
			return 0xFF00FF00;
		}
		int r = percent < 0.5 ? 255 : 255 - (int) (255 * (percent - 0.5) / 0.5);
		int g = percent < 0.5 ? (int) (255 * percent / 0.5) : 255;
		return 0xFF000000 | r << 16 | g << 8;
	}

	private record Part(String text, int color) {
	}

	public enum DistanceColorMode {
		GRADIENT("Gradient"),
		FLAT("Flat");

		private final String label;

		DistanceColorMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
