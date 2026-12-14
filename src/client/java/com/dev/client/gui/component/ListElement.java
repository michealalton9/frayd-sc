package com.dev.client.gui.component;

import com.dev.client.gui.ListPickerScreen;
import com.dev.client.gui.Palette;
import com.dev.client.setting.RegistryListSetting;
import com.dev.client.text.Lang;
import com.dev.client.text.TextRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

public class ListElement extends SettingElement {
	private final RegistryListSetting<?> setting;

	public ListElement(RegistryListSetting<?> setting) {
		super(setting);
		this.setting = setting;
	}

	@Override
	protected void renderContent(GuiGraphics graphics, TextRenderer text, Palette palette, int x, int y, int width, int mouseX, int mouseY) {
		boolean hovered = isOver(x, y, width, HEIGHT, mouseX, mouseY);
		drawLabel(graphics, text, palette, x, y, hovered);
		drawRight(graphics, text, this.setting.get().size() + " picked ›", x, y, width, hovered ? palette.text() : palette.accent());
	}

	@Override
	public boolean mouseClicked(int x, int y, int width, double mouseX, double mouseY, int button) {
		if (button == 0 && isOver(x, y, width, HEIGHT, mouseX, mouseY)) {
			Minecraft mc = Minecraft.getInstance();
			mc.setScreen(picker(this.setting, Lang.get("Choose") + " " + this.setting.displayName(), mc.screen));
			return true;
		}
		return false;
	}

	private static <T> Screen picker(RegistryListSetting<T> setting, String heading, Screen parent) {
		return new ListPickerScreen<>(setting, heading, parent);
	}
}
