package com.dev.client.module.movement;

import com.dev.client.config.WorldBorders.Border;
import com.dev.client.gui.FraydScreens;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.movement.PathStep.Goal;
import com.dev.client.module.movement.PathStep.Path;
import com.dev.client.module.render.BaseFinder;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.ItemLocator.ListMode;
import com.dev.client.module.render.MapBorder;
import com.dev.client.module.render.SeedMapScreen;
import com.dev.client.module.render.PlayerDiEsti;
import com.dev.client.module.render.StructureEsp;
import com.dev.client.module.render.WorldBuffers;
import com.dev.client.module.render.WorldLines;
import com.dev.client.module.render.WorldRenderTypes;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.RegistryListSetting;
import com.dev.client.setting.Setting;
import com.dev.client.setting.TextSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class AutoMove extends Module {
	private static final ExecutorService PLANNER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "Frayd Pathing");
		thread.setDaemon(true);
		thread.setPriority(Thread.NORM_PRIORITY - 1);
		return thread;
	});
	private static final Set<Item> THROWAWAY = Set.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.NETHERRACK, Items.STONE,
			Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF, Items.BLACKSTONE, Items.END_STONE, Items.DEEPSLATE);
	private static final Set<Item> DEFAULT_USABLES = Set.of(Items.FIREWORK_ROCKET, Items.WIND_CHARGE, Items.ENDER_PEARL, Items.WATER_BUCKET,
			Items.BREAD, Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN, Items.COOKED_MUTTON, Items.COOKED_COD, Items.COOKED_SALMON,
			Items.BAKED_POTATO, Items.GOLDEN_CARROT, Items.APPLE, Items.CARROT, Items.SWEET_BERRIES, Items.MELON_SLICE);
	private static final int APPEND_WHEN = 8;
	private static final int MAX_FAILURES = 5;
	private static final double DANGER_RADIUS = 7.0;
	private static final double CREEPER_RADIUS = 9.0;
	private static final double DANGER_SCAN = 48.0;
	private static final double EVADE_RANGE = 3.5;
	private static final double CREEPER_EVADE = 5.0;
	private static final int DANGER_REPLAN_TICKS = 40;
	private static final int PEARL_CHECK_TICKS = 20;
	private static final double PEARL_MIN = 8.0;
	private static final double PEARL_MAX = 30.0;
	private static final double PEARL_DETOUR = 2.5;
	private static final int GOAL_REFRESH_TICKS = 100;
	private static final double WAYPOINT_REACH = 24.0;
	private static final int WAYPOINT_REACH_TICKS = 10;
	private static final double HUNT_FLY_MIN = 64.0;
	private static final int TRAIL_REFRESH_TICKS = 20;
	private static final double TRAIL_REGOAL = 24.0;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.SIMPLE));
	private final BooleanSetting sprint = register(new BooleanSetting("Sprint", true));
	private final BooleanSetting sprintJump = register(new BooleanSetting("Sprint Jump", false));
	private final EnumSetting<Target> target = register(new EnumSetting<>("Target", Target.COORDINATES));
	private final TextSetting targetX = register(new TextSetting("Target X", "", 12));
	private final TextSetting targetY = register(new TextSetting("Target Y", "", 12));
	private final TextSetting targetZ = register(new TextSetting("Target Z", "", 12));
	private final ButtonSetting go = register(new ButtonSetting("Go", this::go));
	private final BooleanSetting breakBlocks = register(new BooleanSetting("Break Blocks", true));
	private final BooleanSetting placeBlocks = register(new BooleanSetting("Place Blocks", true));
	private final BooleanSetting avoidMobs = register(new BooleanSetting("Avoid Mobs", true));
	private final BooleanSetting lookAround = register(new BooleanSetting("Look Around", true));
	private final NumberSetting turnSpeed = register(new NumberSetting("Turn Speed", 100, 40, 250, 5, "%"));
	private final BooleanSetting showPath = register(new BooleanSetting("Show Path", true));
	private final ColorSetting pathColor = register(new ColorSetting("Path Color", 0xFF55CCFF));
	private final HeaderSetting usablesHeader = register(new HeaderSetting("Usables"));
	private final EnumSetting<ListMode> usablesMode = register(new EnumSetting<>("Usables Mode", ListMode.WHITELIST));
	private final RegistryListSetting<Item> usables = register(new RegistryListSetting<>("Usables", BuiltInRegistries.ITEM, item -> item != Items.AIR,
			DEFAULT_USABLES));
	private final NumberSetting eatBelow = register(new NumberSetting("Eat Below", 14, 1, 19, 1, " hunger"));
	private final HeaderSetting elytraHeader = register(new HeaderSetting("Elytra"));
	private final BooleanSetting useElytra = register(new BooleanSetting("Use Elytra", true));
	private final NumberSetting elytraDistance = register(new NumberSetting("Elytra Distance", 300, 100, 3000, 50, " blocks"));
	private final EnumSetting<HeightMode> heightMode = register(new EnumSetting<>("Height Mode", HeightMode.FIXED));
	private final NumberSetting cruiseHeight = register(new NumberSetting("Cruise Height", 40, 10, 120, 5, " blocks"));
	private final NumberSetting climbHeight = register(new NumberSetting("Climb Height", 280, 0, 400, 10, " blocks"));
	private final HeaderSetting sweepHeader = register(new HeaderSetting("Border2Border"));
	private final NumberSetting sweepMargin = register(new NumberSetting("Sweep Margin", 2, 0, 8, 1, " chunks"));
	private final BooleanSetting pauseOnBase = register(new BooleanSetting("Pause On Base", true));
	private final ButtonSetting restartSweep = register(new ButtonSetting("Restart Sweep", this::restartSweep));
	private final HeaderSetting trailHeader = register(new HeaderSetting("Trail Follow"));
	private final NumberSetting followAhead = register(new NumberSetting("Follow Ahead", 96, 32, 256, 8, " blocks"));
	private final NumberSetting giveUpAfter = register(new NumberSetting("Give Up After", 600, 100, 3000, 50, " blocks"));
	private final BooleanSetting useBoats = register(new BooleanSetting("Use Boats", true));
	private final BooleanSetting pickUpBoat = register(new BooleanSetting("Pick Up Boat", true));

	private final HumanAim aim = new HumanAim();
	private final PathWalker walker = new PathWalker();
	private final AutoUsables usable = new AutoUsables();
	private final ElytraPilot pilot = new ElytraPilot();
	private Goal goal;
	private CompletableFuture<Path> planning;
	private AtomicBoolean cancel = new AtomicBoolean();
	private boolean appending;
	private boolean partial;
	private int failures;
	private int ticks;
	private int lastKeys;
	private PathWalker.Control control = PathWalker.Control.NONE;
	private boolean driving;
	private Vec3 lastPosition;
	private boolean pearling;
	private BorderSweep sweep;
	private int seenBases;
	private Goal external;
	private boolean externalFly;
	private boolean externalArrived;
	private boolean externalDig;
	private final DigDown digger = new DigDown();
	private final TrailFollow trail = new TrailFollow();
	private final BoatDriver boat = new BoatDriver();
	private boolean trailLanding;
	private boolean trailWaiting;

	public AutoMove() {
		super("AutoMove", Category.MOVEMENT,
				"Walks for you. Simple holds forward, Travel finds and walks the fastest route to a destination (breaking and placing "
						+ "blocks if allowed), MovementBot heads for a structure, a SeedMap dot or coordinates and flies there with an elytra, "
						+ "Border2Border sweeps a small world border so every chunk loads for base finding, Trail Follow walks, boats and "
						+ "flies along the trail PlayerDi Esti estimates.");
		this.usable.allow(this::allowedItem);
		for (Setting<?> setting : List.<Setting<?>>of(this.breakBlocks, this.placeBlocks, this.avoidMobs, this.lookAround,
				this.usablesHeader, this.usablesMode, this.usables, this.eatBelow)) {
			setting.visibleWhen(this::walking);
		}
		this.sprintJump.visibleWhen(() -> walking() && this.sprint.get());
		this.target.visibleWhen(this::targeted);
		this.go.visibleWhen(this::targeted);
		for (Setting<?> setting : List.<Setting<?>>of(this.trailHeader, this.followAhead, this.giveUpAfter, this.useBoats)) {
			setting.visibleWhen(() -> this.mode.get() == Mode.TRAIL_FOLLOW);
		}
		this.pickUpBoat.visibleWhen(() -> this.mode.get() == Mode.TRAIL_FOLLOW && this.useBoats.get());
		this.turnSpeed.visibleWhen(this::pathing);
		this.showPath.visibleWhen(this::pathing);
		this.pathColor.visibleWhen(() -> pathing() && this.showPath.get());
		this.targetX.visibleWhen(() -> targeted() && this.target.get() == Target.COORDINATES);
		this.targetY.visibleWhen(() -> targeted() && this.target.get() == Target.COORDINATES);
		this.targetZ.visibleWhen(() -> targeted() && this.target.get() == Target.COORDINATES);
		this.elytraHeader.visibleWhen(this::flies);
		this.useElytra.visibleWhen(() -> this.mode.get() == Mode.MOVEMENT_BOT || this.mode.get() == Mode.TRAIL_FOLLOW);
		this.elytraDistance.visibleWhen(() -> this.mode.get() == Mode.MOVEMENT_BOT && this.useElytra.get());
		for (Setting<?> setting : List.<Setting<?>>of(this.heightMode, this.cruiseHeight, this.climbHeight)) {
			setting.visibleWhen(() -> flies() && (this.mode.get() == Mode.BORDER2BORDER || this.useElytra.get()));
		}
		for (Setting<?> setting : List.<Setting<?>>of(this.sweepHeader, this.sweepMargin, this.pauseOnBase, this.restartSweep)) {
			setting.visibleWhen(() -> this.mode.get() == Mode.BORDER2BORDER);
		}
	}

	private Mode mode() {
		if (this.external != null) {
			return this.externalFly ? Mode.MOVEMENT_BOT : Mode.TRAVEL;
		}
		return this.mode.get();
	}

	public static boolean canFly(LocalPlayer player) {
		return ElytraPilot.canFly(player);
	}

	public void driveTo(int x, Integer y, int z) {
		driveTo(x, y, z, false);
	}

	public void driveTo(int x, Integer y, int z, boolean fly) {
		Minecraft mc = Minecraft.getInstance();
		this.walker.clear(mc);
		this.cancel.set(true);
		this.planning = null;
		this.goal = null;
		this.external = new Goal(x, y, z);
		this.externalFly = fly;
		this.externalArrived = false;
		this.externalDig = false;
		this.digger.release(mc);
		if (!fly) {
			this.pilot.stop();
		}
		if (!isEnabled()) {
			setEnabled(true);
		}
	}

	public void digTo(int depth) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		driveTo(player.getBlockX(), depth, player.getBlockZ());
		this.externalDig = true;
	}

	public boolean externalArrived() {
		return this.externalArrived;
	}

	public boolean drivingExternal() {
		return isEnabled() && this.external != null;
	}

	public void releaseExternal() {
		if (this.external != null) {
			this.external = null;
			if (isEnabled()) {
				setEnabled(false);
			}
		}
	}

	private boolean pathing() {
		return mode() != Mode.SIMPLE;
	}

	private boolean walking() {
		return mode() == Mode.TRAVEL || mode() == Mode.MOVEMENT_BOT || mode() == Mode.TRAIL_FOLLOW;
	}

	private boolean targeted() {
		return mode() == Mode.TRAVEL || mode() == Mode.MOVEMENT_BOT;
	}

	private boolean flies() {
		return mode() == Mode.MOVEMENT_BOT || mode() == Mode.BORDER2BORDER || mode() == Mode.TRAIL_FOLLOW;
	}

	private boolean followingTrail() {
		return this.external == null && this.mode.get() == Mode.TRAIL_FOLLOW;
	}

	private boolean allowedItem(ItemStack stack) {
		return this.usables.contains(stack.getItem()) == (this.usablesMode.get() == ListMode.WHITELIST);
	}

	@Override
	protected void onEnable() {
		this.lastKeys = -1;
		this.failures = 0;
		this.pilot.resetHeight();
		this.seenBases = ModuleManager.get(BaseFinder.class).newBases();
		if (pathing()) {
			this.goal = null;
		}
		this.trail.reset();
		this.trailLanding = false;
		this.trailWaiting = false;
		if (mode() == Mode.BORDER2BORDER && this.sweep != null && this.sweep.started() && !this.sweep.done()) {
			ToggleNotifications.info("AutoMove: resuming Border2Border on lane " + this.sweep.lane() + " of " + this.sweep.lanes()
					+ (this.sweep.resuming() ? ", flying back to where it paused first." : "."));
		}
	}

	@Override
	protected void onDisable() {
		Minecraft mc = Minecraft.getInstance();
		if (this.sweep != null && mc.player != null && mode() == Mode.BORDER2BORDER) {
			this.sweep.pauseAt(mc.player.getX(), mc.player.getZ());
		}
		stopAll(mc);
		this.external = null;
		this.externalFly = false;
		this.externalDig = false;
	}

	private void restartSweep() {
		this.sweep = null;
		ToggleNotifications.info("AutoMove: Border2Border will start a new sweep from the nearest corner.");
	}

	private void stopAll(Minecraft mc) {
		this.cancel.set(true);
		this.planning = null;
		this.walker.clear(mc);
		this.digger.release(mc);
		this.boat.reset(mc);
		this.usable.reset(mc);
		this.pilot.stop();
		this.aim.release();
		this.control = PathWalker.Control.NONE;
		this.driving = false;
		this.goal = null;
	}

	private void go() {
		Minecraft mc = Minecraft.getInstance();
		this.walker.clear(mc);
		this.cancel.set(true);
		this.planning = null;
		this.goal = null;
		if (!isEnabled()) {
			setEnabled(true);
		}
	}

	public boolean isDriving() {
		return isEnabled() && this.driving;
	}

	public boolean blocksMouse() {
		return isDriving() && pathing();
	}

	public void applyAim() {
		Minecraft mc = Minecraft.getInstance();
		if (isDriving() && pathing() && mc.player != null) {
			this.aim.apply(mc, mc.player, this.turnSpeed.get() / 100.0 * (this.usable.urgent() ? 3.0 : this.pilot.urgent() ? 6.0 : 1.0));
		}
	}

	public Input input(Input keys) {
		if (!isDriving()) {
			return keys;
		}
		PathWalker.Control c = this.control;
		boolean ownJump = keys.jump() && !ModuleManager.get(Freecam.class).isActive();
		return new Input(c.forward(), c.back(), c.left(), c.right(), c.jump() || ownJump, c.sneak(), c.sprint());
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		this.driving = false;
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null) {
			return;
		}
		if (userInterrupted(mc)) {
			ToggleNotifications.info("AutoMove: stopped, you took the controls.");
			toggle();
			return;
		}
		if (FraydScreens.pausesAutomation(mc)) {
			this.control = PathWalker.Control.NONE;
			this.driving = true;
			return;
		}
		this.driving = true;
		if (mode() == Mode.SIMPLE) {
			this.control = new PathWalker.Control(true, false, false, false, false, false, this.sprint.get());
			return;
		}
		if (mode() == Mode.BORDER2BORDER) {
			sweepTick(mc, player);
			return;
		}
		this.ticks++;
		boolean trail = followingTrail();
		if (this.external != null) {
			this.goal = this.external;
		} else if (trail) {
			if (!trailGoal(mc, player)) {
				this.control = PathWalker.Control.NONE;
				return;
			}
		} else if (this.goal == null || this.target.get() != Target.COORDINATES && this.ticks % GOAL_REFRESH_TICKS == 0) {
			Goal fresh = resolveGoal(mc, player);
			if (fresh == null) {
				if (this.goal == null) {
					toggle();
					return;
				}
			} else if (!fresh.equals(this.goal)) {
				this.goal = fresh;
				this.walker.clear(mc);
				this.cancel.set(true);
				this.planning = null;
			}
		}
		boolean landed = this.external == null || !this.externalFly || player.onGround() || player.isInWater();
		if (!trail && landed && this.goal.reached(BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ()))) {
			if (this.external != null) {
				this.externalArrived = true;
				setEnabled(false);
				return;
			}
			ToggleNotifications.info("AutoMove: arrived at " + this.goal.describe() + ".");
			toggle();
			return;
		}
		if (this.external != null && this.externalDig) {
			digTick(mc, player);
			return;
		}
		if (trail && boatTick(mc, player)) {
			return;
		}
		if (flight(mc, player)) {
			return;
		}
		if (this.usable.clutch(mc, player, this.aim)) {
			this.control = PathWalker.Control.NONE;
			return;
		}
		if (this.usable.awaitingPearl(player)) {
			this.control = PathWalker.Control.NONE;
			return;
		}
		if (teleported(player)) {
			this.walker.clear(mc);
		}
		boolean eating = this.usable.eat(mc, player, (int) Math.round(this.eatBelow.get()));
		plan(mc, player);
		if (!eating && tryPearl(mc, player)) {
			this.control = PathWalker.Control.NONE;
			return;
		}
		this.walker.tick(mc, player, this.aim, this.lookAround.get(), this.sprint.get() && !eating, this.sprintJump.get(), this::isThrowaway,
				stack -> allowedItem(stack) && stack.is(Items.WIND_CHARGE));
		this.control = evade(mc, player, this.walker.control());
		if (this.walker.stuck()) {
			replanFromHere(mc);
		}
	}

	private void digTick(Minecraft mc, LocalPlayer player) {
		if (player.getBlockY() <= this.external.y()) {
			this.digger.release(mc);
			this.externalArrived = true;
			setEnabled(false);
			return;
		}
		if (this.usable.clutch(mc, player, this.aim) || this.usable.eat(mc, player, (int) Math.round(this.eatBelow.get()))) {
			this.digger.release(mc);
			this.control = PathWalker.Control.NONE;
			return;
		}
		this.digger.tick(mc, player, this.aim);
		this.control = this.digger.control();
		if (this.digger.problem() != null) {
			ToggleNotifications.info("AutoMove: stopped digging, " + this.digger.problem() + ".");
			toggle();
		}
	}

	private boolean userInterrupted(Minecraft mc) {
		int keys = (mc.options.keyUp.isDown() ? 1 : 0) | (mc.options.keyDown.isDown() ? 2 : 0) | (mc.options.keyLeft.isDown() ? 4 : 0)
				| (mc.options.keyRight.isDown() ? 8 : 0);
		int previous = this.lastKeys;
		this.lastKeys = keys;
		if (previous < 0 || mc.screen != null) {
			return false;
		}
		int pressed = keys & ~previous;
		return mode() == Mode.SIMPLE ? (pressed & 2) != 0 : pressed != 0;
	}

	private boolean teleported(LocalPlayer player) {
		Vec3 now = player.position();
		boolean jumped = this.lastPosition != null && now.distanceTo(this.lastPosition) > 8.0;
		this.lastPosition = now;
		return jumped;
	}

	private Goal resolveGoal(Minecraft mc, LocalPlayer player) {
		switch (this.target.get()) {
			case COORDINATES -> {
				try {
					int x = (int) Math.floor(Double.parseDouble(this.targetX.get().strip()));
					int z = (int) Math.floor(Double.parseDouble(this.targetZ.get().strip()));
					String y = this.targetY.get().strip();
					return new Goal(x, y.isEmpty() ? null : (int) Math.floor(Double.parseDouble(y)), z);
				} catch (NumberFormatException e) {
					ToggleNotifications.info("AutoMove: type a Target X and Z first (Y is optional).");
					return null;
				}
			}
			case NEAREST_STRUCTURE -> {
				BlockPos center = ModuleManager.get(StructureEsp.class).nearestTarget(player.position(), mc.level.dimension());
				if (center == null) {
					if (this.goal == null) {
						ToggleNotifications.info("AutoMove: StructureESP has no structure to go to (turn it on with Find Nearest and a seed).");
					}
					return null;
				}
				return new Goal(center.getX(), null, center.getZ());
			}
			case SEEDMAP_DOT -> {
				double[] dot = SeedMapScreen.marker(mc.level.dimension());
				if (dot == null) {
					ToggleNotifications.info("AutoMove: drop a dot with Locate on the SeedMap Viewer in this dimension first.");
					return null;
				}
				return new Goal(Mth.floor(dot[0]), null, Mth.floor(dot[1]));
			}
			default -> {
				return null;
			}
		}
	}

	private boolean flight(Minecraft mc, LocalPlayer player) {
		boolean hunting = this.external != null && this.externalFly;
		boolean trail = followingTrail();
		if (mode() != Mode.MOVEMENT_BOT && !trail || !this.useElytra.get() && !hunting) {
			return false;
		}
		if (!this.pilot.active()) {
			boolean far = this.goal.distance(player.getX(), player.getZ()) > (hunting || trail ? HUNT_FLY_MIN : this.elytraDistance.get());
			boolean ground = player.onGround() && !AutoUsables.inDanger(mc, player);
			if (!far || !ElytraPilot.canFly(player) || this.usable.busy() || !ground && !ElytraPilot.canStartAirborne(mc, player)) {
				return false;
			}
			this.walker.clear(mc);
			this.cancel.set(true);
			this.planning = null;
			this.pilot.start(mc, player);
		}
		PathWalker.Control flying = this.pilot.tick(mc, player, this.aim, this.goal, ElytraPilot.rockets(this.usable),
				flightPlan(mc, trail && !this.trailLanding));
		if (flying == null) {
			this.control = PathWalker.Control.NONE;
			return false;
		}
		this.control = flying;
		return true;
	}

	private boolean trailGoal(Minecraft mc, LocalPlayer player) {
		PlayerDiEsti estimator = ModuleManager.get(PlayerDiEsti.class);
		if (!estimator.isEnabled()) {
			ToggleNotifications.info("AutoMove: Trail Follow needs PlayerDi Esti turned on.");
			toggle();
			return false;
		}
		if (this.trailLanding) {
			if (!this.pilot.active() && (player.onGround() || player.isInWater())) {
				ToggleNotifications.info("AutoMove: lost the trail, no direction for " + Math.round(this.giveUpAfter.get()) + " blocks. Stopped.");
				toggle();
				return false;
			}
			return this.goal != null;
		}
		if (this.goal != null && this.ticks % TRAIL_REFRESH_TICKS != 0) {
			return true;
		}
		boolean wasStarted = this.trail.started();
		TrailFollow.Step step = this.trail.next(player.position(), estimator.directions(), this.followAhead.get());
		if (step == null) {
			if (!this.trailWaiting) {
				this.trailWaiting = true;
				ToggleNotifications.info("AutoMove: waiting for PlayerDi Esti to find a trail direction...");
			}
			return false;
		}
		this.trailWaiting = false;
		if (!wasStarted) {
			double bearing = Math.toDegrees(Math.atan2(step.x() - player.getX(), player.getZ() - step.z()));
			ToggleNotifications.info("AutoMove: following the trail, heading " + Math.round((bearing + 360.0) % 360.0) + "°.");
		}
		Goal fresh = new Goal(Mth.floor(step.x()), null, Mth.floor(step.z()));
		if (!step.onTrail() && this.trail.lostFor(player.position()) > this.giveUpAfter.get()) {
			if (this.pilot.active()) {
				this.trailLanding = true;
				this.goal = fresh;
				ToggleNotifications.info("AutoMove: lost the trail, landing.");
				return true;
			}
			ToggleNotifications.info("AutoMove: lost the trail, no direction for " + Math.round(this.giveUpAfter.get()) + " blocks. Stopped.");
			toggle();
			return false;
		}
		if (this.goal == null || this.goal.distance(fresh.x(), fresh.z()) > TRAIL_REGOAL) {
			this.goal = fresh;
			if (!this.boat.active(player)) {
				this.walker.clear(mc);
				this.cancel.set(true);
				this.planning = null;
			}
		}
		return true;
	}

	private boolean boatTick(Minecraft mc, LocalPlayer player) {
		this.boat.cool();
		Vec3 target = new Vec3(this.goal.x() + 0.5, player.getY(), this.goal.z() + 0.5);
		if (!this.boat.active(player)) {
			if (!this.useBoats.get() || this.pilot.active() || this.usable.busy() || !this.boat.wants(mc, player, target)) {
				return false;
			}
			this.walker.clear(mc);
			this.cancel.set(true);
			this.planning = null;
			this.boat.start();
		}
		this.boat.tick(mc, player, this.aim, target, this.pickUpBoat.get());
		this.control = this.boat.control();
		return true;
	}

	private ElytraPilot.Plan flightPlan(Minecraft mc, boolean passThrough) {
		int manual = 0;
		if (mc.screen == null) {
			manual = mc.options.keyJump.isDown() ? 1 : mc.options.keyShift.isDown() ? -1 : 0;
		}
		return new ElytraPilot.Plan(this.cruiseHeight.get(), this.heightMode.get() == HeightMode.DYNAMIC, this.climbHeight.get(), passThrough, manual);
	}

	private void sweepTick(Minecraft mc, LocalPlayer player) {
		this.control = PathWalker.Control.NONE;
		String dimension = mc.level.dimension().identifier().toString();
		Border border = MapBorder.current(mc, mc.level.dimension());
		if (border == null) {
			ToggleNotifications.info("AutoMove: Border2Border needs a world border. Set World Border to Auto (vanilla borders) or Custom in the "
					+ "SeedMap Viewer.");
			toggle();
			return;
		}
		double reach = Math.max(1, mc.options.getEffectiveRenderDistance() - (int) Math.round(this.sweepMargin.get())) * 16.0;
		if (this.sweep == null || !this.sweep.matches(dimension, border, reach)) {
			this.sweep = BorderSweep.plan(dimension, border, reach, player.getX(), player.getZ());
			ToggleNotifications.info("AutoMove: Border2Border sweeping a " + Math.round(border.radius() * 2) + " block border in "
					+ this.sweep.lanes() + " lane" + (this.sweep.lanes() == 1 ? "" : "s") + ", " + Math.round(reach * 2) + " blocks apart.");
		}
		BaseFinder finder = ModuleManager.get(BaseFinder.class);
		if (finder.newBases() != this.seenBases) {
			this.seenBases = finder.newBases();
			BlockPos base = finder.lastBase();
			if (this.pauseOnBase.get() && base != null) {
				ToggleNotifications.info("AutoMove: base found at " + base.getX() + " / " + base.getY() + " / " + base.getZ()
						+ ", Border2Border paused. Turn AutoMove on again to fly back up and carry on.");
				setEnabled(false);
				return;
			}
		}
		if (this.sweep.done()) {
			ToggleNotifications.info("AutoMove: Border2Border finished, every chunk inside the border has been loaded.");
			this.sweep = null;
			toggle();
			return;
		}
		double[] point = this.sweep.target();
		double speed = player.getDeltaMovement().horizontalDistance();
		double dx = point[0] - player.getX();
		double dz = point[1] - player.getZ();
		if (Math.sqrt(dx * dx + dz * dz) < Math.max(WAYPOINT_REACH, speed * WAYPOINT_REACH_TICKS)) {
			boolean wasResume = this.sweep.resuming();
			int lane = this.sweep.lane();
			this.sweep.reached();
			if (this.sweep.done()) {
				return;
			}
			if (!wasResume && this.sweep.lane() != lane) {
				ToggleNotifications.info("AutoMove: Border2Border lane " + this.sweep.lane() + " of " + this.sweep.lanes() + ".");
			}
			point = this.sweep.target();
		}
		this.goal = new Goal(Mth.floor(point[0]), null, Mth.floor(point[1]));
		if (!this.pilot.active()) {
			if (!ElytraPilot.canFly(player)) {
				ToggleNotifications.info("AutoMove: Border2Border needs a working elytra and a dimension without a roof.");
				toggle();
				return;
			}
			boolean ground = player.onGround() && !AutoUsables.inDanger(mc, player);
			if (!ground && !ElytraPilot.canStartAirborne(mc, player)) {
				return;
			}
			this.pilot.start(mc, player);
		}
		PathWalker.Control flying = this.pilot.tick(mc, player, this.aim, this.goal, ElytraPilot.rockets(this.usable), flightPlan(mc, true));
		this.control = flying == null ? PathWalker.Control.NONE : flying;
	}

	private void plan(Minecraft mc, LocalPlayer player) {
		if (this.planning != null) {
			if (!this.planning.isDone()) {
				return;
			}
			Path path = this.planning.isCompletedExceptionally() ? null : this.planning.join();
			boolean append = this.appending;
			this.planning = null;
			if (path == null || path.steps().isEmpty()) {
				if (!append && ++this.failures >= MAX_FAILURES) {
					ToggleNotifications.info("AutoMove: can't find a way towards " + this.goal.describe() + " from here.");
					toggle();
				}
				return;
			}
			this.failures = 0;
			this.partial = !path.complete();
			if (append) {
				this.walker.append(path.steps());
			} else {
				this.walker.follow(path.steps());
			}
			return;
		}
		if (this.walker.done()) {
			startPlan(mc, player, start(mc, player), false);
		} else if (this.partial && this.walker.remaining() <= APPEND_WHEN) {
			List<PathStep> steps = this.walker.steps();
			startPlan(mc, player, steps.get(steps.size() - 1).to(), true);
			this.partial = false;
		} else if (this.avoidMobs.get() && this.ticks % DANGER_REPLAN_TICKS == 0 && mobNearPath(mc)) {
			replanFromHere(mc);
		}
	}

	private void replanFromHere(Minecraft mc) {
		this.walker.clear(mc);
		this.cancel.set(true);
		this.planning = null;
	}

	private static BlockPos start(Minecraft mc, LocalPlayer player) {
		BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ());
		return mc.level.getBlockState(feet).getCollisionShape(mc.level, feet).isEmpty() ? feet : feet.above();
	}

	private void startPlan(Minecraft mc, LocalPlayer player, BlockPos from, boolean append) {
		PathWorld world = snapshot(mc, player);
		Goal goal = this.goal;
		AtomicBoolean cancel = new AtomicBoolean();
		this.cancel = cancel;
		this.appending = append;
		this.planning = CompletableFuture.supplyAsync(() -> PathFinder.find(world, from, goal, cancel::get), PLANNER);
	}

	private PathWorld snapshot(Minecraft mc, LocalPlayer player) {
		Inventory inventory = player.getInventory();
		ItemStack[] hotbar = new ItemStack[Inventory.SELECTION_SIZE];
		boolean throwaway = false;
		boolean bucket = false;
		boolean wind = false;
		for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
			ItemStack stack = inventory.getItem(slot);
			hotbar[slot] = stack.copy();
			throwaway |= isThrowaway(stack);
			bucket |= allowedItem(stack) && stack.is(Items.WATER_BUCKET);
			wind |= allowedItem(stack) && stack.is(Items.WIND_CHARGE);
		}
		bucket &= !Boolean.TRUE.equals(mc.level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, player.blockPosition()));
		Holder<Enchantment> efficiency = mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(Enchantments.EFFICIENCY).orElse(null);
		return new PathWorld(mc.level, this.breakBlocks.get(), this.placeBlocks.get() && throwaway, bucket, wind, hotbar, efficiency,
				dangers(mc, player));
	}

	private List<PathWorld.Danger> dangers(Minecraft mc, LocalPlayer player) {
		List<PathWorld.Danger> dangers = new ArrayList<>();
		if (!this.avoidMobs.get()) {
			return dangers;
		}
		AABB area = player.getBoundingBox().inflate(DANGER_SCAN);
		for (Entity entity : mc.level.getEntities((Entity) null, area, entity -> entity instanceof Enemy && entity.isAlive())) {
			boolean creeper = entity instanceof Creeper;
			dangers.add(new PathWorld.Danger(entity.position(), creeper ? CREEPER_RADIUS : DANGER_RADIUS, creeper ? 8.0 : 5.0));
		}
		return dangers;
	}

	private boolean mobNearPath(Minecraft mc) {
		List<PathStep> steps = this.walker.steps();
		int end = Math.min(steps.size(), this.walker.index() + 10);
		for (int i = this.walker.index(); i < end; i++) {
			Vec3 at = Vec3.atBottomCenterOf(steps.get(i).to());
			if (!mc.level.getEntities((Entity) null, new AABB(at, at).inflate(4.0), entity -> entity instanceof Enemy && entity.isAlive()).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private PathWalker.Control evade(Minecraft mc, LocalPlayer player, PathWalker.Control control) {
		if (!this.avoidMobs.get() || control.sneak() || !control.forward() && !control.back() && !control.left() && !control.right()) {
			return control;
		}
		Vec3 push = Vec3.ZERO;
		AABB area = player.getBoundingBox().inflate(CREEPER_EVADE);
		for (Entity entity : mc.level.getEntities((Entity) null, area, entity -> entity instanceof Enemy && entity.isAlive())) {
			Vec3 away = player.position().subtract(entity.position()).multiply(1.0, 0.0, 1.0);
			double distance = away.length();
			boolean fusing = entity instanceof Creeper creeper && creeper.getSwelling(1.0F) > 0.0F;
			double range = fusing ? CREEPER_EVADE : EVADE_RANGE;
			if (distance < range && distance > 0.01) {
				push = push.add(away.scale((range - distance) / (distance * range) * (fusing ? 3.0 : 1.5)));
			}
		}
		if (push.lengthSqr() < 1.0E-4) {
			return control;
		}
		float yaw = player.getYRot();
		Vec3 wanted = movement(control, yaw).add(push);
		PathWalker.Control keys = PathWalker.keys(player, wanted, true);
		return new PathWalker.Control(keys.forward(), keys.back(), keys.left(), keys.right(), control.jump(), false, keys.sprint());
	}

	private static Vec3 movement(PathWalker.Control control, float yaw) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		double f = (control.forward() ? 1 : 0) - (control.back() ? 1 : 0);
		double r = (control.right() ? 1 : 0) - (control.left() ? 1 : 0);
		return forward.scale(f).add(right.scale(r));
	}

	private boolean tryPearl(Minecraft mc, LocalPlayer player) {
		if (this.ticks % PEARL_CHECK_TICKS != 0 && !this.pearling) {
			return false;
		}
		List<PathStep> steps = this.walker.steps();
		int index = this.walker.index();
		if (steps.isEmpty() || index >= steps.size()) {
			this.pearling = false;
			return false;
		}
		Vec3 eyes = player.position();
		int walked = 0;
		for (int i = index; i < steps.size(); i++) {
			walked++;
			BlockPos to = steps.get(i).to();
			Vec3 landing = Vec3.atBottomCenterOf(to);
			double straight = Math.sqrt(Math.pow(landing.x - eyes.x, 2) + Math.pow(landing.z - eyes.z, 2));
			if (straight < PEARL_MIN || straight > PEARL_MAX || walked < straight * PEARL_DETOUR) {
				continue;
			}
			this.pearling = this.usable.throwPearl(mc, player, this.aim, landing);
			return this.pearling;
		}
		this.pearling = false;
		return false;
	}

	private boolean isThrowaway(ItemStack stack) {
		return THROWAWAY.contains(stack.getItem());
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || !this.showPath.get() || !pathing() || mc.level == null) {
			return;
		}
		if (mode() == Mode.BORDER2BORDER) {
			renderSweep(mc);
			return;
		}
		List<PathStep> steps = this.walker.steps();
		if (steps.isEmpty()) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		int color = this.pathColor.get();
		for (int i = Math.max(0, this.walker.index() - 1); i < steps.size(); i++) {
			PathStep step = steps.get(i);
			Vec3 from = Vec3.atBottomCenterOf(step.from()).add(0.0, 0.05, 0.0);
			Vec3 to = Vec3.atBottomCenterOf(step.to()).add(0.0, 0.05, 0.0);
			WorldLines.segment(lines, pose, camera, from, to, color);
		}
		Vec3 end = Vec3.atBottomCenterOf(steps.get(steps.size() - 1).to());
		WorldLines.box(lines, pose, camera, new AABB(end.x - 0.3, end.y, end.z - 0.3, end.x + 0.3, end.y + 0.6, end.z + 0.3), color);
	}

	private void renderSweep(Minecraft mc) {
		if (this.sweep == null || mc.player == null) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH);
		int color = this.pathColor.get();
		double y = mc.player.getY();
		Vec3 from = mc.player.position();
		List<double[]> points = this.sweep.remaining();
		for (int i = 0; i < Math.min(points.size(), 4); i++) {
			Vec3 to = new Vec3(points.get(i)[0], y, points.get(i)[1]);
			WorldLines.segment(lines, pose, camera, from, to, color);
			from = to;
		}
	}

	public enum Mode {
		SIMPLE("Simple"),
		TRAVEL("Travel"),
		MOVEMENT_BOT("MovementBot"),
		BORDER2BORDER("Border2Border"),
		TRAIL_FOLLOW("Trail Follow");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum HeightMode {
		FIXED("Fixed"),
		DYNAMIC("Dynamic");

		private final String label;

		HeightMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum Target {
		COORDINATES("Coordinates"),
		NEAREST_STRUCTURE("Nearest Structure"),
		SEEDMAP_DOT("SeedMap Dot");

		private final String label;

		Target(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
