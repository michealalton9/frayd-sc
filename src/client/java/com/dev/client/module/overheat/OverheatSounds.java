package com.dev.client.module.overheat;

import com.dev.Frayd;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

final class OverheatSounds {
	static final SoundEvent WALL_ATTACH = event("wall_attach");
	static final SoundEvent WALL_LET_GO = event("wall_let_go");
	static final SoundEvent WALL_SLIDE = event("wall_slide");
	static final SoundEvent DASH = event("dash");
	static final SoundEvent RECHARGE = event("recharge");
	static final SoundEvent AIR_JUMP_RECHARGE = event("air_jump_recharge");
	static final SoundEvent AIR_JUMP = event("air_jump");
	static final SoundEvent SLIDE_START = event("slide_start");
	static final SoundEvent SLIDE_SLIDING = event("slide_sliding");
	static final SoundEvent SLIDE_SLIDING_LOOP = event("slide_sliding_loop");
	static final SoundEvent SLIDE_END = event("slide_end");
	static final SoundEvent ABILITY_GAIN = event("ability_gain");
	static final SoundEvent ABILITY_REMOVE = event("ability_remove");

	private static final float VOLUME = 0.8F;

	private final Overheat module;
	private WallSlideSound wallSlide;
	private SlideSound slide;

	OverheatSounds(Overheat module) {
		this.module = module;
	}

	void play(LocalPlayer player, SoundEvent sound) {
		if (this.module.playsSounds()) {
			player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, VOLUME, 1.0F, false);
		}
	}

	void startSlide(LocalPlayer player) {
		stopSlide();
		if (this.module.playsSounds()) {
			this.slide = new SlideSound(player, false);
			Minecraft.getInstance().getSoundManager().play(this.slide);
		}
	}

	void loopSlide(LocalPlayer player) {
		if (this.module.playsSounds() && (this.slide == null || !this.slide.isLooping())) {
			this.slide = new SlideSound(player, true);
			Minecraft.getInstance().getSoundManager().play(this.slide);
		}
	}

	void stopSlide() {
		if (this.slide != null) {
			this.slide.fadeOut();
			this.slide = null;
		}
	}

	void updateWallSlide(LocalPlayer player, boolean wallRunning) {
		if (!this.module.playsSounds()) {
			wallRunning = false;
		}
		if (this.wallSlide == null || this.wallSlide.isStopped()) {
			if (!wallRunning) {
				this.wallSlide = null;
				return;
			}
			this.wallSlide = new WallSlideSound(player);
			Minecraft.getInstance().getSoundManager().play(this.wallSlide);
			return;
		}
		this.wallSlide.setActive(wallRunning);
	}

	void stopAll() {
		Minecraft mc = Minecraft.getInstance();
		if (this.wallSlide != null) {
			mc.getSoundManager().stop(this.wallSlide);
			this.wallSlide = null;
		}
		if (this.slide != null) {
			mc.getSoundManager().stop(this.slide);
			this.slide = null;
		}
	}

	void muteLoops() {
		if (!this.module.playsSounds()) {
			stopSlide();
		}
	}

	private static SoundEvent event(String name) {
		return SoundEvent.createVariableRangeEvent(Frayd.id("overheat." + name));
	}
}
