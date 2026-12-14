package com.dev.client.module.render;

import com.dev.client.module.ModuleManager;
import com.dev.client.module.MouseSteps;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.movement.AutoMove;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class DonutHunt {
	private static final int TUNNEL_STEP = 32;
	private static final long RTP_TIMEOUT_MILLIS = 20_000L;
	private static final long LANDING_MILLIS = 3_000L;
	private static final int RTP_TRIES = 3;
	private static final double TELEPORT_DISTANCE = 64.0;
	private static final long CAM_DELAY_MILLIS = 1_500L;
	private static final double CAM_Y = 450.0;
	private static final double ORBIT_SECONDS = 10.0;
	private static final long RTP_GRACE_MILLIS = 2_000L;
	private static final long MAINTENANCE_RETRY_MILLIS = 2_000L;
	private static final double LOOK_DOWN_RATE = 8.0;
	private static final double LOOK_DOWN_PITCH = 90.0;

	private State state = State.IDLE;
	private Mode mode = Mode.TUNNEL;
	private Direction direction = Direction.EAST;
	private int depth = -58;
	private long waitUntil;
	private long lastRtp;
	private int tries;
	private Vec3 rtpFrom;
	private int seenBases;
	private Settings settings;
	private int surfaceY;
	private String pendingStop;
	private boolean camOwned;
	private boolean skipRequested;
	private final List<BaseFinder.Spot> queue = new ArrayList<>();
	private BaseFinder.Spot watching;
	private int spotCount;
	private long retryAt;
	private final MouseSteps lookSteps = new MouseSteps();
	private long lastLookNanos;

	boolean active() {
		return this.state != State.IDLE;
	}

	void start(Minecraft mc, Settings settings, int bases) {
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		this.settings = settings;
		this.mode = settings.mode();
		this.depth = settings.depth();
		this.direction = settings.direction() == Heading.FACING ? player.getDirection() : settings.direction().direction;
		this.seenBases = bases;
		this.tries = 0;
		this.pendingStop = null;
		this.skipRequested = false;
		this.retryAt = 0L;
		this.queue.clear();
		if (this.mode == Mode.FLY && !AutoMove.canFly(player)) {
			ToggleNotifications.info("DonutFinder: Fly needs an elytra with some durability left, worn, in a dimension without a roof.");
			return;
		}
		if (camMode()) {
			ToggleNotifications.info("DonutFinder: hunt started (RTP with Freecam), scanning from above" + (settings.moveCam() ? " and showing each base"
					: "") + ". Press Stop Hunt to stop.");
			startCam(mc, player);
			return;
		}
		ToggleNotifications.info("DonutFinder: hunt started (" + this.mode + (this.mode == Mode.TUNNEL || this.mode == Mode.FLY
				? ", heading " + name(this.direction) : "")
				+ "), digging to Y " + this.depth + ". Press a movement key or Stop Hunt to stop.");
		dig(mc, player);
	}

	private boolean camMode() {
		return this.mode == Mode.RTP && this.settings.freecam();
	}

	boolean spectating() {
		return this.state == State.SPECTATING;
	}

	void skip() {
		if (this.state == State.SPECTATING) {
			this.skipRequested = true;
		}
	}

	void stop(Minecraft mc, String reason) {
		stop(mc, reason, false);
	}

	private void stop(Minecraft mc, String reason, boolean keepCamera) {
		if (this.state == State.IDLE) {
			return;
		}
		this.state = State.IDLE;
		this.queue.clear();
		ModuleManager.get(AutoMove.class).releaseExternal();
		if (this.camOwned && !keepCamera) {
			ModuleManager.get(Freecam.class).setEnabled(false);
		}
		this.camOwned = false;
		if (reason != null) {
			ToggleNotifications.info("DonutFinder: hunt stopped, " + reason + ".");
		}
	}

	void tick(Minecraft mc, Settings settings, BaseFinder finder, boolean scanned) {
		int bases = finder.newBases();
		BlockPos lastBase = finder.lastBase();
		if (this.state == State.IDLE) {
			return;
		}
		this.settings = settings;
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			stop(mc, "you left the world");
			return;
		}
		boolean airborne = this.state == State.FLYING;
		if (player.getHealth() <= settings.stopHealth()) {
			if (!airborne) {
				stop(mc, "your health is low");
				return;
			}
			this.pendingStop = "your health is low";
		}
		if (player.isInLava()) {
			stop(mc, "you're in lava");
			return;
		}
		if ((this.state == State.CAM_SCAN || this.state == State.SPECTATING) && !ModuleManager.get(Freecam.class).isEnabled()) {
			this.camOwned = false;
			stop(mc, "Freecam was turned off");
			return;
		}
		if (bases != this.seenBases) {
			this.seenBases = bases;
			if (camMode() && (this.state == State.COOLDOWN || this.state == State.RTP_WAIT)) {
				lateFind(mc, player, finder);
				return;
			}
			if (settings.stopOnBase() && !camMode()) {
				String found = "found a base" + (lastBase != null ? " at " + lastBase.getX() + " / " + lastBase.getY() + " / " + lastBase.getZ() : "");
				if (!airborne || lastBase == null) {
					stop(mc, found);
					return;
				}
				this.pendingStop = found;
				ToggleNotifications.info("DonutFinder: " + found + ", landing there.");
				ModuleManager.get(AutoMove.class).driveTo(lastBase.getX(), null, lastBase.getZ(), true);
			}
		}
		AutoMove move = ModuleManager.get(AutoMove.class);
		long now = System.currentTimeMillis();
		switch (this.state) {
			case DIGGING -> {
				if (move.externalArrived() || player.getBlockY() <= this.depth + 1) {
					move.releaseExternal();
					this.state = State.SCANNING;
					this.waitUntil = now + (long) (settings.scanSeconds() * 1000.0);
				} else if (!move.isEnabled()) {
					stop(mc, "AutoMove stopped before reaching Y " + this.depth);
				}
			}
			case SCANNING -> {
				if (now < this.waitUntil || !scanned) {
					return;
				}
				switch (this.mode) {
					case TUNNEL -> tunnel(mc, player);
					case RTP -> {
						if (now >= this.lastRtp + (long) (settings.rtpCooldownSeconds() * 1000.0)) {
							rtp(mc, player, now);
						}
					}
					case DIG -> stop(mc, "finished scanning at Y " + this.depth);
					case FLY -> surface(mc, player);
				}
			}
			case TUNNELING -> {
				if (move.externalArrived()) {
					tunnel(mc, player);
				} else if (!move.isEnabled()) {
					stop(mc, "AutoMove stopped (blocked, or you took the controls)");
				}
			}
			case RTP_WAIT -> {
				if (player.position().distanceTo(this.rtpFrom) > TELEPORT_DISTANCE) {
					this.state = State.LANDING;
					this.waitUntil = now + (camMode() ? CAM_DELAY_MILLIS : LANDING_MILLIS);
					this.tries = 0;
				} else if (now > this.lastRtp + RTP_TIMEOUT_MILLIS) {
					if (++this.tries >= RTP_TRIES) {
						stop(mc, "the RTP command didn't teleport you (" + RTP_TRIES + " tries)");
					} else {
						this.state = State.COOLDOWN;
					}
				}
			}
			case SURFACING -> {
				if (move.externalArrived() || player.getBlockY() >= this.surfaceY - 1 && mc.level.canSeeSky(player.blockPosition())) {
					move.releaseExternal();
					fly(mc, player);
				} else if (!move.isEnabled()) {
					stop(mc, "AutoMove couldn't climb back to the surface");
				}
			}
			case FLYING -> {
				if (move.externalArrived()) {
					if (this.pendingStop != null) {
						stop(mc, this.pendingStop);
					} else {
						dig(mc, player);
					}
				} else if (!move.isEnabled()) {
					stop(mc, "AutoMove stopped the flight");
				}
			}
			case LANDING -> {
				if (now >= this.waitUntil) {
					if (camMode()) {
						startCam(mc, player);
					} else {
						dig(mc, player);
					}
				}
			}
			case COOLDOWN -> {
				if (this.retryAt != 0L) {
					if (now >= this.retryAt) {
						this.retryAt = 0L;
						rtp(mc, player, now);
					}
				} else if (now >= this.waitUntil && now >= this.lastRtp + (long) (settings.rtpCooldownSeconds() * 1000.0)) {
					rtp(mc, player, now);
				}
			}
			case CAM_SCAN -> {
				if (now >= this.waitUntil && scanned) {
					decide(mc, player, finder);
				}
			}
			case SPECTATING -> {
				if (this.skipRequested) {
					this.skipRequested = false;
					if (this.queue.isEmpty()) {
						ToggleNotifications.info("DonutFinder: no more bases here, moving on.");
						nextRtp(mc);
					} else {
						spectateNext(mc);
					}
				}
			}
			default -> {
			}
		}
	}

	private void startCam(Minecraft mc, LocalPlayer player) {
		ModuleManager.get(Freecam.class).place(mc, new Vec3(player.getX(), CAM_Y, player.getZ()), player.getYRot(), 90.0F);
		this.camOwned = true;
		this.state = State.CAM_SCAN;
		this.waitUntil = System.currentTimeMillis() + (long) (this.settings.scanSeconds() * 1000.0);
	}

	private void decide(Minecraft mc, LocalPlayer player, BaseFinder finder) {
		double range = (mc.options.getEffectiveRenderDistance() + 1) * 16.0;
		List<BaseFinder.Spot> spots = finder.spotsNear(player.getX(), player.getZ(), range);
		if (spots.isEmpty()) {
			nextRtp(mc);
			return;
		}
		BaseFinder.Spot best = spots.get(0);
		if (this.settings.moveCam()) {
			this.queue.clear();
			this.queue.addAll(spots);
			this.spotCount = spots.size();
			ToggleNotifications.info("DonutFinder: " + spots.size() + " base" + (spots.size() == 1 ? "" : "s")
					+ " here, showing the highest rated first. Press Skip for the next one.");
			spectateNext(mc);
		} else {
			stop(mc, "found " + spots.size() + " base" + (spots.size() == 1 ? "" : "s") + ", the best at " + best.pos().getX() + " / "
					+ best.pos().getY() + " / " + best.pos().getZ() + ". Hunting is paused until you press Start Hunt (turn Freecam off to go back)",
					true);
		}
	}

	private void lateFind(Minecraft mc, LocalPlayer player, BaseFinder finder) {
		double range = (mc.options.getEffectiveRenderDistance() + 1) * 16.0;
		if (finder.spotsNear(player.getX(), player.getZ(), range).isEmpty()) {
			return;
		}
		this.retryAt = 0L;
		if (!ModuleManager.get(Freecam.class).isEnabled()) {
			ModuleManager.get(Freecam.class).place(mc, new Vec3(player.getX(), CAM_Y, player.getZ()), player.getYRot(), 90.0F);
		}
		this.camOwned = true;
		decide(mc, player, finder);
	}

	void onMessage(String text) {
		if (this.state == State.RTP_WAIT && text.toLowerCase(Locale.ROOT).contains("maintenance")) {
			this.state = State.COOLDOWN;
			this.retryAt = System.currentTimeMillis() + MAINTENANCE_RETRY_MILLIS;
		}
	}

	private void spectateNext(Minecraft mc) {
		this.watching = this.queue.remove(0);
		this.state = State.SPECTATING;
		ModuleManager.get(Freecam.class).orbit(mc, Vec3.atCenterOf(this.watching.pos()), this.settings.orbitRadius(), this.settings.orbitHeight(), ORBIT_SECONDS);
	}

	private void nextRtp(Minecraft mc) {
		if (this.camOwned) {
			ModuleManager.get(Freecam.class).setEnabled(false);
			this.camOwned = false;
		}
		this.queue.clear();
		this.state = State.COOLDOWN;
		this.waitUntil = System.currentTimeMillis() + RTP_GRACE_MILLIS;
	}

	private void dig(Minecraft mc, LocalPlayer player) {
		if (player.getBlockY() <= this.depth + 1) {
			this.state = State.SCANNING;
			this.waitUntil = System.currentTimeMillis() + (long) (this.settings.scanSeconds() * 1000.0);
			return;
		}
		this.state = State.DIGGING;
		ModuleManager.get(AutoMove.class).digTo(this.depth);
	}

	private void tunnel(Minecraft mc, LocalPlayer player) {
		this.state = State.TUNNELING;
		int x = player.getBlockX() + this.direction.getStepX() * TUNNEL_STEP;
		int z = player.getBlockZ() + this.direction.getStepZ() * TUNNEL_STEP;
		ModuleManager.get(AutoMove.class).driveTo(x, this.depth, z);
	}

	private void surface(Minecraft mc, LocalPlayer player) {
		if (!AutoMove.canFly(player)) {
			stop(mc, "Fly needs a worn elytra with durability left, in a dimension without a roof");
			return;
		}
		int top = mc.level.getMinY();
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				top = Math.max(top, mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX() + dx, player.getBlockZ() + dz));
			}
		}
		this.surfaceY = top;
		this.state = State.SURFACING;
		ModuleManager.get(AutoMove.class).driveTo(player.getBlockX(), top, player.getBlockZ());
	}

	private void fly(Minecraft mc, LocalPlayer player) {
		this.state = State.FLYING;
		int distance = (int) Math.round(this.settings.flyDistance());
		int x = player.getBlockX() + this.direction.getStepX() * distance;
		int z = player.getBlockZ() + this.direction.getStepZ() * distance;
		ModuleManager.get(AutoMove.class).driveTo(x, null, z, true);
	}

	private void rtp(Minecraft mc, LocalPlayer player, long now) {
		String command = this.settings.rtpCommand().strip();
		if (command.startsWith("/")) {
			command = command.substring(1);
		}
		if (command.isEmpty()) {
			stop(mc, "the RTP Command is empty");
			return;
		}
		this.rtpFrom = player.position();
		this.lastRtp = now;
		this.state = State.RTP_WAIT;
		player.connection.sendCommand(command);
	}

	void lookDown(Minecraft mc) {
		long nanos = System.nanoTime();
		double seconds = this.lastLookNanos == 0L ? 0.0 : Math.min(0.1, (nanos - this.lastLookNanos) / 1.0E9);
		this.lastLookNanos = nanos;
		LocalPlayer player = mc.player;
		if (this.state == State.IDLE || player == null || ModuleManager.get(AutoMove.class).isDriving()) {
			this.lookSteps.reset();
			return;
		}
		double delta = LOOK_DOWN_PITCH - player.getXRot();
		if (delta <= 0.05 || seconds <= 0.0) {
			return;
		}
		double step = Math.max(delta * (1.0 - Math.exp(-LOOK_DOWN_RATE * seconds)), Math.min(delta, 0.5));
		this.lookSteps.turn(mc, player, 0.0, step + 0.2);
	}

	String status() {
		return switch (this.state) {
			case IDLE -> null;
			case DIGGING -> "digging to Y " + this.depth;
			case SCANNING -> "scanning at Y " + this.depth + " (" + Math.max(0L, (this.waitUntil - System.currentTimeMillis() + 999L) / 1000L) + " s)";
			case TUNNELING -> "tunnelling " + name(this.direction) + " at Y " + this.depth;
			case RTP_WAIT -> "waiting for the teleport";
			case SURFACING -> "climbing back to the surface (Y " + this.surfaceY + ")";
			case FLYING -> this.pendingStop != null ? "landing, then stopping (" + this.pendingStop + ")"
					: "flying " + Math.round(this.settings.flyDistance()) + " blocks " + name(this.direction);
			case LANDING -> camMode() ? "teleported, lifting the camera" : "landed, digging down next";
			case COOLDOWN -> this.retryAt != 0L ? "the RTP area is in maintenance, retrying" : "waiting to RTP ("
					+ Math.max(0L, (Math.max(this.waitUntil, this.lastRtp + (long) (this.settings.rtpCooldownSeconds() * 1000.0))
					- System.currentTimeMillis() + 999L) / 1000L) + " s)";
			case CAM_SCAN -> "scanning from above (" + Math.max(0L, (this.waitUntil - System.currentTimeMillis() + 999L) / 1000L) + " s)";
			case SPECTATING -> "base " + (this.spotCount - this.queue.size()) + " of " + this.spotCount + ", score "
					+ Math.round(this.watching.score()) + " (Skip for the next)";
		};
	}

	private static String name(Direction direction) {
		String text = direction.getSerializedName();
		return Character.toUpperCase(text.charAt(0)) + text.substring(1);
	}

	record Settings(Mode mode, int depth, Heading direction, String rtpCommand, double scanSeconds, double rtpCooldownSeconds, boolean stopOnBase,
			double stopHealth, double flyDistance, boolean freecam, boolean moveCam, double orbitRadius,
			double orbitHeight) {
	}

	private enum State {
		IDLE,
		DIGGING,
		SCANNING,
		TUNNELING,
		RTP_WAIT,
		SURFACING,
		FLYING,
		LANDING,
		COOLDOWN,
		CAM_SCAN,
		SPECTATING
	}

	enum Mode {
		DIG("Dig Down"),
		TUNNEL("Tunnel"),
		RTP("RTP"),
		FLY("Fly");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	enum Heading {
		FACING("Facing", null),
		NORTH("North", Direction.NORTH),
		EAST("East", Direction.EAST),
		SOUTH("South", Direction.SOUTH),
		WEST("West", Direction.WEST);

		private final String label;
		private final Direction direction;

		Heading(String label, Direction direction) {
			this.label = label;
			this.direction = direction;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
