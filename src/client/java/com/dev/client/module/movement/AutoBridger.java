package com.dev.client.module.movement;

import com.dev.client.gui.ClickGuiScreen;
import com.dev.client.gui.ListPickerScreen;
import com.dev.client.hook.Access;
import com.dev.client.hud.HudEditorScreen;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.Freecam;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Random;
import java.util.function.Predicate;

public class AutoBridger extends Module {
	private static final double EDGE_LOOKAHEAD = 0.3;
	private static final int CLICK_GAP = 2;
	private static final double FALL_DEPTH = 0.5;
	private static final double HALF_WIDTH = 0.3;
	private static final double FALL_MARGIN = 0.02;
	private static final double MIN_STEP = 0.05;
	private static final double CROUCH_HOLD = 0.25;
	private static final double MIN_PAST = 0.05;
	private static final double MIN_BACK = 0.2;
	private static final int STEP_TIMEOUT = 30;
	private static final int RETRY_FLAT = 4;
	private static final int LEGACY_RETRY_TICKS = 4;
	private static final int UNKNOWN = -1;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.DETECT_EDGE));
	private final NumberSetting shiftTime = register(new NumberSetting("Shift Time", 0.05, 0.05, 1.0, 0.05, "s"));
	private final NumberSetting interval = register(new NumberSetting("Shift Interval", 5, 1, 40, 1, " ticks"));
	private final NumberSetting duration = register(new NumberSetting("Shift Duration", 3, 1, 20, 1, " ticks"));
	private final NumberSetting placeDelay = register(new NumberSetting("Place Delay", 0, 0, 19, 1, " ticks"));
	private final BooleanSetting str = register(new BooleanSetting("STR", true));
	private final NumberSetting strMin = register(new NumberSetting("STR Min", 0, 0, 3, 1, " ticks"));
	private final NumberSetting strMax = register(new NumberSetting("STR Max", 2, 0, 3, 1, " ticks"));
	private final BooleanSetting staircase = register(new BooleanSetting("Staircase", false));
	private final NumberSetting stepEvery = register(new NumberSetting("Step Every", 3, 1, 10, 1, " blocks"));
	private final BooleanSetting autoAim = register(new BooleanSetting("Auto Aim", false));
	private final NumberSetting cameraSpeed = register(new NumberSetting("Camera Speed", 50, 1, 100, 1, "%"));
	private final NumberSetting camOffset = register(new NumberSetting("Cam Offset", 20, 0, 100, 1, "%"));

	private final Random random = new Random();
	private final BridgeAim aim = new BridgeAim();

	private boolean sneaking;
	private boolean jumping;
	private boolean aligned;
	private boolean turning;
	private int clickCooldown;
	private int shiftTicksLeft;
	private int placeWait;
	private int cycleTick;
	private int cycleWalk;
	private int cycleCrouch;
	private int cyclePlace;
	private boolean placedThisCycle;
	private Direction direction = Direction.SOUTH;
	private int level;
	private BlockPos tip = BlockPos.ZERO;
	private float bridgeYaw;
	private int flatLeft;
	private Step step = Step.NONE;
	private int stepTicks;
	private BlockPos stepBase = BlockPos.ZERO;
	private BlockPos stepTip = BlockPos.ZERO;
	private boolean leftGround;
	private boolean stepPlaced;
	private int heldKeys = UNKNOWN;

	public AutoBridger() {
		super("AutoBridger", Category.WORLD, "Bridges for you by faking real key presses and timings.");
		this.shiftTime.visibleWhen(() -> this.mode.get() == Mode.DETECT_EDGE || this.mode.get() == Mode.DETECT_EDGE_LEGACY);
		this.shiftTime.displayAs(seconds -> String.format("%.2f", seconds).replaceAll("0$", "") + "s");
		this.interval.visibleWhen(() -> this.mode.get() == Mode.DELAY);
		this.duration.visibleWhen(() -> this.mode.get() == Mode.DELAY);
		this.placeDelay.visibleWhen(() -> this.mode.get() == Mode.DELAY);
		this.str.visibleWhen(() -> this.mode.get() != Mode.GOD_BRIDGE);
		this.strMin.visibleWhen(() -> this.str.get() && this.mode.get() != Mode.GOD_BRIDGE);
		this.strMax.visibleWhen(() -> this.str.get() && this.mode.get() != Mode.GOD_BRIDGE);
		this.staircase.visibleWhen(this::hasOptions);
		this.stepEvery.visibleWhen(this::staircaseOn);
		this.autoAim.visibleWhen(this::hasOptions);
		this.cameraSpeed.visibleWhen(this::usesAutoAim);
		this.camOffset.visibleWhen(this::usesAutoAim);
	}

	@Override
	protected void onEnable() {
		this.sneaking = true;
		this.jumping = false;
		this.aligned = false;
		this.clickCooldown = 0;
		this.shiftTicksLeft = 0;
		this.placeWait = 0;
		this.cycleTick = 0;
		rollCycle();
		this.placedThisCycle = false;
		this.flatLeft = this.stepEvery.get().intValue();
		this.step = Step.NONE;
		this.heldKeys = UNKNOWN;
		this.aim.clear();
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		this.direction = Direction.getApproximateNearest(Ledge.inputDirection(player, 1.0, -1.0));
		this.bridgeYaw = Mth.wrapDegrees(this.direction.toYRot() + 135.0F);
		this.level = Mth.floor(player.getY() - 1.0E-3);
		BlockPos on = player.getOnPos();
		this.tip = new BlockPos(on.getX(), this.level, on.getZ());
		this.turning = usesAutoAim();
	}

	@Override
	protected void onDisable() {
		this.aim.clear();
	}

	public void tick(Minecraft mc) {
		if (this.mode.get() != Mode.DETECT_EDGE_LEGACY) {
			update(mc);
		}
	}

	public void startTick(Minecraft mc) {
		if (this.mode.get() == Mode.DETECT_EDGE_LEGACY) {
			update(mc);
		}
	}

	private void update(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null || paused(mc)) {
			return;
		}
		boolean pressed = pressedMovementKey(mc) && !ModuleManager.get(Freecam.class).isActive();
		if (!(player.getMainHandItem().getItem() instanceof BlockItem) || player.getY() < this.level + 1 - FALL_DEPTH
				|| pressed) {
			toggle();
			return;
		}
		if (this.clickCooldown > 0) {
			this.clickCooldown--;
		}
		this.jumping = false;
		if (player.onGround() && this.step == Step.NONE) {
			followBridge(mc, player);
		}

		if (this.turning) {
			this.sneaking = true;
			this.turning = usesAutoAim() && (!this.aim.isActive() || !this.aim.settled(player));
		} else if (this.step != Step.NONE) {
			tickStep(mc, player);
		} else if (this.mode.get() == Mode.GOD_BRIDGE) {
			tickGodBridge(mc, player);
		} else if (this.mode.get() == Mode.DETECT_EDGE_LEGACY) {
			tickLegacy(mc, player);
		} else if (!this.aligned) {
			this.sneaking = true;
			BlockPos placed = placeFlat(mc, player);
			if (placed != null) {
				this.aligned = true;
				placedFlat(placed);
			}
		} else if (this.mode.get() == Mode.DETECT_EDGE) {
			tickDetectEdge(mc, player);
		} else {
			tickDelay(mc, player);
		}
		updateAim(player);
	}

	private void tickDetectEdge(Minecraft mc, LocalPlayer player) {
		boolean atEdge = player.onGround() && atEdge(mc, player);
		if (atEdge && this.shiftTicksLeft <= 0) {
			this.shiftTicksLeft = (int) Math.round(this.shiftTime.get() * 20.0) + strTicks();
		}
		this.sneaking = atEdge || this.shiftTicksLeft > 0;
		if (this.sneaking) {
			BlockPos placed = placeFlat(mc, player);
			if (placed != null) {
				placedFlat(placed);
			}
		}
		if (this.shiftTicksLeft > 0) {
			this.shiftTicksLeft--;
		}
	}

	private void tickLegacy(Minecraft mc, LocalPlayer player) {
		boolean atEdge = player.onGround() && atEdge(mc, player);
		if (!this.aligned) {
			this.sneaking = true;
			if (atEdge && clickLegacy(mc)) {
				this.aligned = true;
			}
			return;
		}
		if (atEdge) {
			if (this.shiftTicksLeft <= 0) {
				this.shiftTicksLeft = (int) Math.round(this.shiftTime.get() * 20.0) + strTicks();
				this.placeWait = strTicks();
			}
			if (this.placeWait > 0) {
				this.placeWait--;
			} else {
				clickLegacy(mc);
			}
		}
		this.sneaking = atEdge || this.shiftTicksLeft > 0;
		if (this.shiftTicksLeft > 0) {
			this.shiftTicksLeft--;
		}
	}

	private boolean clickLegacy(Minecraft mc) {
		if (this.clickCooldown > 0 || mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.BLOCK) {
			return false;
		}
		Access.startUseItem(mc);
		this.clickCooldown = LEGACY_RETRY_TICKS;
		return true;
	}

	private void tickDelay(Minecraft mc, LocalPlayer player) {
		this.cycleTick++;
		if (this.cycleTick >= this.cycleWalk + this.cycleCrouch) {
			this.cycleTick = 0;
			rollCycle();
			this.placedThisCycle = false;
		}
		if (player.onGround() && atEdge(mc, player) && this.cycleTick < this.cycleWalk) {
			this.cycleTick = this.cycleWalk;
		}
		this.sneaking = this.cycleTick >= this.cycleWalk;
		if (!this.placedThisCycle && this.cycleTick >= this.cycleWalk + this.cyclePlace) {
			BlockPos placed = placeFlat(mc, player);
			if (placed != null) {
				this.placedThisCycle = true;
				placedFlat(placed);
			}
		}
	}

	private void tickGodBridge(Minecraft mc, LocalPlayer player) {
		placeFlat(mc, player);
		double next = Math.max(stepAlong(player), MIN_STEP) + FALL_MARGIN;
		this.sneaking = player.onGround() && Ledge.wouldFall(mc, player, Ledge.inputDirection(player, 1.0, -1.0), next);
	}

	private void tickStep(Minecraft mc, LocalPlayer player) {
		this.sneaking = true;
		if (this.step == Step.RUN_UP) {
			if (--this.stepTicks <= 0 && player.onGround()) {
				this.step = Step.AIRBORNE;
				this.stepTicks = 0;
				this.leftGround = false;
				this.stepPlaced = false;
				this.jumping = true;
			}
			return;
		}
		this.stepTicks++;
		if (!player.onGround()) {
			this.leftGround = true;
		}
		this.jumping = !this.leftGround;
		if (!this.stepPlaced && this.leftGround) {
			this.stepPlaced = place(mc, player, hit -> hit.getDirection() == Direction.UP
					&& (hit.getBlockPos().equals(this.stepBase) || hit.getBlockPos().equals(this.stepTip))
					&& under(player, hit.getBlockPos())) != null;
		}
		if (this.stepPlaced) {
			double aboveStep = player.getY() - (this.level + 2);
			this.sneaking = aboveStep < player.maxUpStep() && atEdge(mc, player);
		}
		if (this.leftGround && player.onGround() || this.stepTicks > STEP_TIMEOUT) {
			finishStep(player);
		}
	}

	private void placedFlat(BlockPos placed) {
		if (!staircaseOn() || --this.flatLeft > 0) {
			return;
		}
		this.step = Step.RUN_UP;
		this.stepTicks = 1 + strTicks();
		this.stepTip = placed;
		this.stepBase = placed.relative(this.direction.getOpposite());
	}

	private void finishStep(LocalPlayer player) {
		if (player.onGround() && player.getY() > this.level + 1.5) {
			this.level++;
			this.flatLeft = this.stepEvery.get().intValue();
		} else {
			this.flatLeft = RETRY_FLAT;
		}
		this.step = Step.NONE;
		this.shiftTicksLeft = 0;
	}

	private static boolean under(LocalPlayer player, BlockPos pos) {
		AABB box = player.getBoundingBox();
		return pos.getX() < box.maxX && pos.getX() + 1 > box.minX && pos.getZ() < box.maxZ && pos.getZ() + 1 > box.minZ;
	}

	private void followBridge(Minecraft mc, LocalPlayer player) {
		BlockPos on = player.getOnPos();
		if (on.getY() == this.level) {
			this.tip = on;
		}
		for (int i = 0; i < 8 && !mc.level.getBlockState(this.tip.relative(this.direction)).canBeReplaced(); i++) {
			this.tip = this.tip.relative(this.direction);
		}
	}

	private void updateAim(LocalPlayer player) {
		if (!usesAutoAim()) {
			this.aim.clear();
		} else if (this.step == Step.NONE) {
			this.aim.target(this.bridgeYaw, flatPitch(player, this.bridgeYaw), this.camOffset.get() / 100.0);
		}
	}

	private float flatPitch(LocalPlayer player, float yaw) {
		double edge = edge(this.tip);
		boolean crouched = this.mode.get() != Mode.GOD_BRIDGE || this.sneaking;
		double past;
		if (crouched) {
			past = CROUCH_HOLD;
		} else {
			double now = alongOf(player.getX(), player.getZ()) - edge;
			double stepLength = Math.max(stepAlong(player), MIN_STEP);
			double limit = HALF_WIDTH - FALL_MARGIN;
			past = now >= limit ? now : now + stepLength * Math.floor((limit - now) / stepLength);
			past = Math.max(past, MIN_PAST);
		}
		double eyeY = this.level + 1 + player.getEyeHeight(crouched ? Pose.CROUCHING : Pose.STANDING);
		return pitchToward(edge + past, eyeY, edge, this.level + 0.5, yaw);
	}

	private float pitchToward(double eyeAlong, double eyeY, double pointAlong, double pointY, float yaw) {
		double radians = Math.toRadians(yaw);
		double back = this.direction.getStepX() * Math.sin(radians) - this.direction.getStepZ() * Math.cos(radians);
		double horizontal = (eyeAlong - pointAlong) / Math.max(back, MIN_BACK);
		return (float) Math.toDegrees(Math.atan2(eyeY - pointY, Math.max(horizontal, 1.0E-3)));
	}

	private BlockPos placeFlat(Minecraft mc, LocalPlayer player) {
		return place(mc, player, hit -> hit.getDirection() == this.direction && hit.getBlockPos().getY() == this.level);
	}

	private BlockPos place(Minecraft mc, LocalPlayer player, Predicate<BlockHitResult> wanted) {
		if (this.clickCooldown > 0 || !(mc.hitResult instanceof BlockHitResult hit)
				|| hit.getType() != HitResult.Type.BLOCK || !wanted.test(hit)) {
			return null;
		}
		BlockPos target = hit.getBlockPos().relative(hit.getDirection());
		if (!mc.level.getBlockState(target).canBeReplaced() || player.getBoundingBox().intersects(new AABB(target))) {
			return null;
		}
		Access.startUseItem(mc);
		this.clickCooldown = CLICK_GAP;
		return mc.level.getBlockState(target).canBeReplaced() ? null : target;
	}

	private void rollCycle() {
		this.cycleWalk = this.interval.get().intValue() + strTicks();
		this.cycleCrouch = this.duration.get().intValue() + strTicks();
		this.cyclePlace = Math.min(this.placeDelay.get().intValue(), this.cycleCrouch - 1);
	}

	private int strTicks() {
		if (!this.str.get()) {
			return 0;
		}
		int min = (int) Math.min(this.strMin.get(), this.strMax.get());
		int max = (int) Math.max(this.strMin.get(), this.strMax.get());
		return min + this.random.nextInt(max - min + 1);
	}

	public Input input(Input keys) {
		if (!isDriving()) {
			return keys;
		}
		boolean walk = !this.turning && (this.step == Step.NONE || this.step == Step.AIRBORNE && this.stepPlaced);
		boolean ownJump = keys.jump() && !ModuleManager.get(Freecam.class).isActive();
		boolean jump = this.step != Step.NONE ? this.jumping : ownJump;
		return new Input(false, walk, walk, false, jump, this.sneaking, false);
	}

	public boolean isDriving() {
		Minecraft mc = Minecraft.getInstance();
		return isEnabled() && mc.player != null && !paused(mc);
	}

	public void applyAim() {
		Minecraft mc = Minecraft.getInstance();
		if (isDriving()) {
			this.aim.apply(mc, mc.player, this.cameraSpeed.get() / 100.0);
		}
	}

	public boolean blocksMouse() {
		return isEnabled() && this.aim.isActive();
	}

	private boolean usesAutoAim() {
		return this.mode.get() == Mode.GOD_BRIDGE || this.autoAim.get() && hasOptions();
	}

	private boolean staircaseOn() {
		return this.staircase.get() && hasOptions();
	}

	private boolean hasOptions() {
		return this.mode.get() == Mode.DETECT_EDGE || this.mode.get() == Mode.DELAY;
	}

	private double alongOf(double x, double z) {
		return x * this.direction.getStepX() + z * this.direction.getStepZ();
	}

	private double edge(BlockPos pos) {
		return alongOf(pos.getX() + 0.5, pos.getZ() + 0.5) + 0.5;
	}

	private double stepAlong(LocalPlayer player) {
		return alongOf(player.getX(), player.getZ()) - alongOf(player.xo, player.zo);
	}

	private static boolean paused(Minecraft mc) {
		return mc.screen != null && !(mc.screen instanceof ClickGuiScreen || mc.screen instanceof ListPickerScreen<?>
				|| mc.screen instanceof HudEditorScreen);
	}

	private boolean pressedMovementKey(Minecraft mc) {
		Options options = mc.options;
		int held = (options.keyUp.isDown() ? 1 : 0) | (options.keyDown.isDown() ? 2 : 0)
				| (options.keyLeft.isDown() ? 4 : 0) | (options.keyRight.isDown() ? 8 : 0);
		boolean pressed = this.heldKeys != UNKNOWN && (held & ~this.heldKeys) != 0;
		this.heldKeys = held;
		return pressed;
	}

	private static boolean atEdge(Minecraft mc, LocalPlayer player) {
		return Ledge.wouldFall(mc, player, Ledge.inputDirection(player, 1.0, -1.0), EDGE_LOOKAHEAD);
	}

	public enum Mode {
		DETECT_EDGE("Detect Edge V2"),
		DETECT_EDGE_LEGACY("Detect Edge (Legacy)"),
		DELAY("Delay"),
		GOD_BRIDGE("God Bridge");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	private enum Step {
		NONE,
		RUN_UP,
		AIRBORNE
	}
}
