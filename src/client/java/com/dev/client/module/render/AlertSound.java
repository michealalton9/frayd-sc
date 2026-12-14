package com.dev.client.module.render;

import com.dev.Frayd;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public enum AlertSound {
	DING("Ding", null, 1.6F),
	WII_NOTIF("Wii Notif", "wii_notif", 1.0F),
	GRINDR_NOTIF("Grindr Notif", "grindr_notif", 1.0F),
	PUPA_V1("Pupa V1", "pupa_v1", 1.0F),
	PUPA_V2("Pupa V2", "pupa_v2", 1.0F),
	TF2_NOTIF("TF2 Notif", "tf2_notif", 1.0F),
	LUMINESCENCE_NOTIF("Luminescence Notif", "luminescence_notif", 1.0F),
	MACROCHASMIC_NOTIF("Macrochasmic Notif", "macrochasmic_notif", 1.0F);

	private final String label;
	private final SoundEvent event;
	private final float pitch;

	AlertSound(String label, String file, float pitch) {
		this.label = label;
		this.event = file == null ? null : SoundEvent.createVariableRangeEvent(Frayd.id("alert." + file));
		this.pitch = pitch;
	}

	public void play(Minecraft mc, float volume) {
		if (volume <= 0.0F) {
			return;
		}
		SoundEvent event = this.event != null ? this.event : SoundEvents.NOTE_BLOCK_PLING.value();
		mc.getSoundManager().play(SimpleSoundInstance.forUI(event, this.pitch, volume));
	}

	@Override
	public String toString() {
		return this.label;
	}
}
