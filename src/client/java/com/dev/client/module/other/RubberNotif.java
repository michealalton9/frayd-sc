package com.dev.client.module.other;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;

public class RubberNotif extends Module {
	private static final int HISTORY_TICKS = 100;
	private static final double HISTORY_MATCH = 1.0;
	private static final double MOVING = 0.05;
	private static final int MOTION_TICKS = 10;
	private static final int SETTLE_TICKS = 40;
	private static final long STREAK_MILLIS = 3000;

	private final NumberSetting minDistance = register(new NumberSetting("Min Distance", 0.3, 0, 5, 0.1, " blocks"));
	private final NumberSetting maxDistance = register(new NumberSetting("Max Distance", 20, 5, 100, 1, " blocks"));
	private final BooleanSetting sound = register(new BooleanSetting("Sound", false));

	private final Deque<Vec3> history = new ArrayDeque<>();
	private LocalPlayer tracked;
	private long lastSetback;
	private int streak;

	public RubberNotif() {
		super("RubberNotif", Category.CLIENT,
				"Tells you when the server pulls you back (rubberbanding), like after moving too fast, and how far.");
	}

	@Override
	protected void onDisable() {
		this.history.clear();
		this.tracked = null;
		this.streak = 0;
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null) {
			this.history.clear();
			this.tracked = null;
			return;
		}
		if (player != this.tracked) {
			this.history.clear();
			this.tracked = player;
		}
		this.history.addLast(player.position());
		while (this.history.size() > HISTORY_TICKS) {
			this.history.removeFirst();
		}
	}

	public void onPosition(ClientboundPlayerPositionPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || player != this.tracked || player.tickCount < SETTLE_TICKS || player.isPassenger()) {
			return;
		}
		Vec3 current = player.position();
		Vec3 target = PositionMoveRotation.calculateAbsolute(PositionMoveRotation.of(player), packet.change(), packet.relatives()).position();
		double distance = target.distanceTo(current);
		if (distance < this.minDistance.get() || distance > this.maxDistance.get()) {
			return;
		}
		if (!wasHere(target) && !behind(current, target)) {
			return;
		}
		long now = System.currentTimeMillis();
		this.streak = now - this.lastSetback <= STREAK_MILLIS ? this.streak + 1 : 1;
		this.lastSetback = now;
		String text = "Rubberbanded: pulled back " + String.format(Locale.ROOT, "%.1f", distance) + " blocks"
				+ (this.streak > 1 ? " (x" + this.streak + ")" : "");
		ToggleNotifications.notice(text);
		if (this.sound.get()) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F));
		}
	}

	private boolean wasHere(Vec3 target) {
		for (Vec3 position : this.history) {
			if (position.distanceToSqr(target) <= HISTORY_MATCH * HISTORY_MATCH) {
				return true;
			}
		}
		return false;
	}

	private boolean behind(Vec3 current, Vec3 target) {
		if (this.history.isEmpty()) {
			return false;
		}
		Vec3 start = current;
		int ticks = 0;
		Iterator<Vec3> recent = this.history.descendingIterator();
		while (recent.hasNext() && ticks < MOTION_TICKS) {
			start = recent.next();
			ticks++;
		}
		Vec3 motion = current.subtract(start);
		if (ticks == 0 || motion.length() < MOVING * ticks) {
			return false;
		}
		return target.subtract(current).dot(motion) < 0.0;
	}
}
