package com.dev.client.module.overheat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

final class WallSlideSound extends AbstractTickableSoundInstance {
	private static final float TARGET_VOLUME = 0.56F;
	private static final int FADE_IN_TICKS = 4;
	private static final int FADE_OUT_TICKS = 4;

	private final LocalPlayer player;
	private boolean active = true;
	private float fade;

	WallSlideSound(LocalPlayer player) {
		super(OverheatSounds.WALL_SLIDE, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
		this.player = player;
		this.looping = true;
		this.delay = 0;
		this.volume = 0.0F;
		this.x = player.getX();
		this.y = player.getY();
		this.z = player.getZ();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	void setActive(boolean active) {
		this.active = active;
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
		this.fade = Mth.clamp(this.fade + (this.active ? 1.0F / FADE_IN_TICKS : -1.0F / FADE_OUT_TICKS), 0.0F, 1.0F);
		this.volume = TARGET_VOLUME * this.fade;
		if (!this.active && this.fade <= 0.0F) {
			stop();
		}
	}
}
