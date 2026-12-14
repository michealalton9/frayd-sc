package com.dev.client.module;

import com.dev.client.module.other.NoHack;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.setting.Setting;
import com.dev.client.text.Lang;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Module {
	public static final String COMING_SOON = "Coming soon.";

	private final String name;
	private final Category category;
	private final String description;
	private final List<Setting<?>> settings = new ArrayList<>();
	private final KeybindSetting keybind;
	private boolean enabled;

	protected Module(String name, Category category, String description) {
		this.name = name;
		this.category = category;
		this.description = description;
		this.keybind = register(new KeybindSetting("Keybind"));
	}

	protected <S extends Setting<?>> S register(S setting) {
		setting.setOwner(this.name);
		this.settings.add(setting);
		return setting;
	}

	public void toggle() {
		if (NoHack.blocks(this)) {
			return;
		}
		setEnabled(!this.enabled);
		ToggleNotifications.send(this);
	}

	public void setEnabled(boolean enabled) {
		if (NoHack.defers(this, enabled) || this.enabled == enabled) {
			return;
		}
		this.enabled = enabled;
		if (enabled) {
			onEnable();
		} else {
			onDisable();
		}
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}

	public String getName() {
		return this.name;
	}

	public String getDescription() {
		return this.description;
	}

	public String displayName() {
		return Lang.get(this.name);
	}

	public String displayDescription() {
		return Lang.get(this.description);
	}

	public Category getCategory() {
		return this.category;
	}

	public boolean isStub() {
		return COMING_SOON.equals(this.description);
	}

	public boolean holdsKey() {
		return false;
	}

	public KeybindSetting getKeybind() {
		return this.keybind;
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	public boolean isSwitchedOn() {
		return this.enabled || NoHack.isPending(this);
	}

	public List<Setting<?>> getSettings() {
		return Collections.unmodifiableList(this.settings);
	}
}
