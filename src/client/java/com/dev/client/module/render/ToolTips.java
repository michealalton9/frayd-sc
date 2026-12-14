package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public class ToolTips extends Module {
	private static final int COLUMNS = 9;
	private static final int SLOT = 18;
	private static final int MAX_SLOTS = 54;
	private static final int PLAIN_TINT = 0x8B8B8B;
	private static final Set<String> CONTENT_KEYS = Set.of("item.container.item_count", "item.container.more_items");

	private final BooleanSetting containerPreview = register(new BooleanSetting("Container Preview", true));
	private final BooleanSetting mapPreview = register(new BooleanSetting("Map Preview", true));
	private final NumberSetting mapSize = register(new NumberSetting("Map Size", 96, 48, 128, 8, " px"));
	private final BooleanSetting durability = register(new BooleanSetting("Durability", true));
	private final BooleanSetting food = register(new BooleanSetting("Food Values", true));

	public ToolTips() {
		super("ToolTips", Category.WORLD,
				"Better item tooltips: shulker box and container contents as a grid, filled maps as a picture, exact durability and food values.");
		this.mapSize.visibleWhen(this.mapPreview::get);
	}

	public Optional<TooltipComponent> image(Optional<TooltipComponent> original, ItemStack stack) {
		if (!isEnabled() || original.isPresent()) {
			return original;
		}
		ContainerPreview container = container(stack);
		if (container != null) {
			return Optional.of(container);
		}
		if (this.mapPreview.get() && stack.getItem() instanceof MapItem) {
			MapId id = stack.get(DataComponents.MAP_ID);
			if (id != null) {
				return Optional.of(new MapPreview(id, (int) Math.round(this.mapSize.get())));
			}
		}
		return original;
	}

	private ContainerPreview container(ItemStack stack) {
		if (!this.containerPreview.get()) {
			return null;
		}
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
		if (contents == null || contents.nonEmptyStream().findAny().isEmpty()) {
			return null;
		}
		List<ItemStack> items = contents.stream().toList();
		int size = Math.min(MAX_SLOTS, Math.max(COLUMNS * 3, (items.size() + COLUMNS - 1) / COLUMNS * COLUMNS));
		NonNullList<ItemStack> slots = NonNullList.withSize(size, ItemStack.EMPTY);
		contents.copyInto(slots);
		int tint = PLAIN_TINT;
		if (Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock shulker) {
			DyeColor color = shulker.getColor();
			tint = color == null ? 0x9A6C9A : color.getTextureDiffuseColor() & 0xFFFFFF;
		}
		return new ContainerPreview(List.copyOf(slots), tint);
	}

	public void addLines(ItemStack stack, TooltipFlag flag, List<Component> lines) {
		if (!isEnabled() || lines.isEmpty()) {
			return;
		}
		if (container(stack) != null) {
			lines.removeIf(line -> line.getContents() instanceof TranslatableContents translatable && CONTENT_KEYS.contains(translatable.getKey()));
		}
		int at = 1;
		if (this.durability.get() && stack.isDamageableItem() && !flag.isAdvanced()) {
			int max = stack.getMaxDamage();
			int left = max - stack.getDamageValue();
			float fraction = max <= 0 ? 0.0F : left / (float) max;
			int color = Mth.hsvToRgb(fraction / 3.0F, 1.0F, 1.0F);
			lines.add(Math.min(at++, lines.size()), Component.literal("Durability: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(left + " / " + max).withColor(color)));
		}
		FoodProperties properties = stack.get(DataComponents.FOOD);
		if (this.food.get() && properties != null) {
			lines.add(Math.min(at, lines.size()), Component.literal("Food: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(Integer.toString(properties.nutrition())).withStyle(ChatFormatting.GOLD))
					.append(Component.literal("  Saturation: ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal(String.format("%.1f", properties.saturation())).withStyle(ChatFormatting.YELLOW)));
		}
	}

	public static ClientTooltipComponent client(TooltipComponent data) {
		if (data instanceof ContainerPreview preview) {
			return new ClientContainer(preview);
		}
		if (data instanceof MapPreview preview) {
			return new ClientMap(preview);
		}
		return null;
	}

	record ContainerPreview(List<ItemStack> items, int tint) implements TooltipComponent {
	}

	record MapPreview(MapId id, int size) implements TooltipComponent {
	}

	private record ClientContainer(ContainerPreview preview) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return rows() * SLOT + 6;
		}

		@Override
		public int getWidth(Font font) {
			return COLUMNS * SLOT + 4;
		}

		private int rows() {
			return (this.preview.items().size() + COLUMNS - 1) / COLUMNS;
		}

		@Override
		public void renderImage(Font font, int x, int y, int width, int height, GuiGraphics graphics) {
			int tint = this.preview.tint();
			int rows = rows();
			graphics.fill(x, y + 1, x + COLUMNS * SLOT + 4, y + 1 + rows * SLOT + 4, 0xC0 << 24 | tint);
			for (int i = 0; i < this.preview.items().size(); i++) {
				int slotX = x + 2 + i % COLUMNS * SLOT;
				int slotY = y + 3 + i / COLUMNS * SLOT;
				graphics.fill(slotX, slotY, slotX + SLOT - 1, slotY + SLOT - 1, 0x60000000);
				ItemStack stack = this.preview.items().get(i);
				if (!stack.isEmpty()) {
					graphics.renderItem(stack, slotX, slotY);
					graphics.renderItemDecorations(font, stack, slotX, slotY);
				}
			}
		}
	}

	private record ClientMap(MapPreview preview) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return this.preview.size() + 4;
		}

		@Override
		public int getWidth(Font font) {
			return this.preview.size();
		}

		@Override
		public void renderImage(Font font, int x, int y, int width, int height, GuiGraphics graphics) {
			Minecraft mc = Minecraft.getInstance();
			int size = this.preview.size();
			MapItemSavedData data = mc.level == null ? null : MapItem.getSavedData(this.preview.id(), mc.level);
			if (data == null) {
				graphics.fill(x, y + 2, x + size, y + 2 + size, 0x80000000);
				String text = "Map not loaded";
				graphics.drawString(font, text, x + (size - font.width(text)) / 2, y + 2 + (size - font.lineHeight) / 2, 0xFFAAAAAA);
				return;
			}
			Identifier texture = mc.getMapTextureManager().prepareMapTexture(this.preview.id(), data);
			graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y + 2, 0.0F, 0.0F, size, size, size, size);
		}
	}
}
