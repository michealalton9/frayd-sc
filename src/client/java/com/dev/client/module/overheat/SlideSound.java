package com.dev.client.module.overheat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

final class SlideSound extends AbstractTickableSoundInstance {
	private static final float TARGET_VOLUME = 0.56F;
	private static final int FADE_IN_TICKS = 2;
	private static final int FADE_OUT_TICKS = 3;

	private final LocalPlayer player;
	private boolean fading;
	private float fade;

	SlideSound(LocalPlayer player, boolean loop) {
		super(loop ? OverheatSounds.SLIDE_SLIDING_LOOP : OverheatSounds.SLIDE_SLIDING, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
		this.player = player;
		this.looping = loop;
		this.delay = 0;
		this.fade = loop ? 0.0F : 1.0F;
		this.volume = TARGET_VOLUME * this.fade;
		this.x = player.getX();
		this.y = player.getY();
		this.z = player.getZ();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	void fadeOut() {
		this.fading = true;
	}

	@Override
	public void tick() {
		if (this.player.isRemoved() || !this.player.isAlive()) {
			stop();
			return;
		}
		this.x = this.player.getX();
		this.y = this.player.getY();
		this.z = this.player.getZ();
		if (!this.fading) {
			this.fade = Math.min(this.fade + 1.0F / FADE_IN_TICKS, 1.0F);
			this.volume = TARGET_VOLUME * this.fade;
			return;
		}
		this.fade -= 1.0F / FADE_OUT_TICKS;
		if (this.fade <= 0.0F) {
			this.volume = 0.0F;
			stop();
			return;
		}
		this.volume = TARGET_VOLUME * this.fade;
	}
}
