package com.dev.client.module.movement;

import com.dev.client.gui.FraydScreens;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class AntiAfk extends Module {
	private static final int WALK_TICKS = 40;
	private static final double ARRIVED = 0.3;

	private final NumberSetting minInterval = register(new NumberSetting("Min Interval", 20, 3, 300, 1, " s"));
	private final NumberSetting maxInterval = register(new NumberSetting("Max Interval", 60, 3, 300, 1, " s"));
	private final BooleanSetting onlyIdle = register(new BooleanSetting("Only When Idle", true));
	private final NumberSetting idleAfter = register(new NumberSetting("Idle After", 30, 5, 300, 5, " s"));
	private final HeaderSetting actionsHeader = register(new HeaderSetting("Actions"));
	private final BooleanSetting look = register(new BooleanSetting("Look Around", true));
	private final NumberSetting lookRange = register(new NumberSetting("Look Range", 35, 5, 180, 5, "°"));
	private final BooleanSetting walk = register(new BooleanSetting("Walk", true));
	private final NumberSetting walkDistance = register(new NumberSetting("Walk Distance", 1.5, 0.5, 8, 0.5, " blocks"));
	private final BooleanSetting jump = register(new BooleanSetting("Jump", false));
	private final BooleanSetting sneak = register(new BooleanSetting("Sneak", false));
	private final BooleanSetting punch = register(new BooleanSetting("Punch", false));

	private final Random random = new Random();
	private final HumanAim aim = new HumanAim();
	private long nextAction;
	private long lastActivity;
	private Vec3 anchor;
	private Vec3 walkTarget;
	private int walkTicks;
	private int lookTicks;
	private int sneakTicks;
	private boolean jumpNow;
	private Input keys = Input.EMPTY;

	public AntiAfk() {
		super("AntiAFK", Category.PLAYER,
				"Makes small random moves now and then so you don't get kicked for being AFK: looking around, stepping, jumping, sneaking or punching.");
		this.idleAfter.visibleWhen(this.onlyIdle::get);
		this.lookRange.visibleWhen(this.look::get);
		this.walkDistance.visibleWhen(this.walk::get);
	}

	@Override
	protected void onEnable() {
		this.lastActivity = System.currentTimeMillis();
		this.anchor = null;
		schedule();
	}

	@Override
	protected void onDisable() {
		stopActions();
	}

	private void schedule() {
		double min = Math.min(this.minInterval.get(), this.maxInterval.get());
		double max = Math.max(this.minInterval.get(), this.maxInterval.get());
		this.nextAction = System.currentTimeMillis() + Math.round((min + this.random.nextDouble() * (max - min)) * 1000.0);
	}

	private void stopActions() {
		this.walkTarget = null;
		this.walkTicks = 0;
		this.lookTicks = 0;
		this.sneakTicks = 0;
		this.jumpNow = false;
		this.keys = Input.EMPTY;
		this.aim.release();
	}

	public void onMouse(double yaw, double pitch) {
		if (yaw != 0.0 || pitch != 0.0) {
			activity();
		}
	}

	private void activity() {
		this.lastActivity = System.currentTimeMillis();
		this.anchor = null;
		if (busy()) {
			stopActions();
			schedule();
		}
	}

	private boolean busy() {
		return this.walkTarget != null || this.lookTicks > 0 || this.sneakTicks > 0 || this.jumpNow;
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || ModuleManager.get(AutoMove.class).isDriving()) {
			if (busy()) {
				stopActions();
			}
			return;
		}
		if (userInput(mc)) {
			activity();
			return;
		}
		long now = System.currentTimeMillis();
		boolean idle = !this.onlyIdle.get() || now - this.lastActivity >= this.idleAfter.get() * 1000.0;
		if (!idle || FraydScreens.pausesAutomation(mc) && !busy()) {
			return;
		}
		if (this.anchor == null) {
			this.anchor = player.position();
		}
		this.keys = Input.EMPTY;
		boolean acting = continueActions(player);
		if (!acting && now >= this.nextAction) {
			startActions(mc, player);
			schedule();
		}
	}

	private static boolean userInput(Minecraft mc) {
		for (KeyMapping key : new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight, mc.options.keyJump,
				mc.options.keyShift, mc.options.keyAttack, mc.options.keyUse}) {
			if (key.isDown()) {
				return true;
			}
		}
		return false;
	}

	private boolean continueActions(LocalPlayer player) {
		boolean acting = false;
		boolean forward = false;
		boolean back = false;
		boolean left = false;
		boolean right = false;
		if (this.walkTarget != null) {
			Vec3 direction = this.walkTarget.subtract(player.position());
			if (--this.walkTicks <= 0 || direction.horizontalDistance() < ARRIVED) {
				this.walkTarget = null;
			} else {
				PathWalker.Control control = PathWalker.keys(player, direction, false);
				forward = control.forward();
				back = control.back();
				left = control.left();
				right = control.right();
				acting = true;
			}
		}
		if (this.lookTicks > 0) {
			this.lookTicks--;
			if (this.lookTicks == 0) {
				this.aim.release();
			}
			acting = true;
		}
		boolean sneaking = this.sneakTicks > 0;
		if (sneaking) {
			this.sneakTicks--;
			acting = true;
		}
		boolean jumping = this.jumpNow;
		this.jumpNow = false;
		this.keys = new Input(forward, back, left, right, jumping, sneaking, false);
		return acting || jumping;
	}

	private void startActions(Minecraft mc, LocalPlayer player) {
		List<Runnable> actions = new ArrayList<>();
		if (this.look.get()) {
			actions.add(() -> lookAround(player));
		}
		if (this.walk.get()) {
			actions.add(() -> step(mc, player));
		}
		if (this.jump.get()) {
			actions.add(() -> this.jumpNow = player.onGround());
		}
		if (this.sneak.get()) {
			actions.add(() -> this.sneakTicks = 5 + this.random.nextInt(15));
		}
		if (this.punch.get()) {
			actions.add(() -> player.swing(InteractionHand.MAIN_HAND));
		}
		if (actions.isEmpty()) {
			return;
		}
		int count = actions.size() == 1 || this.random.nextFloat() < 0.6F ? 1 : 2;
		for (int i = 0; i < count && !actions.isEmpty(); i++) {
			actions.remove(this.random.nextInt(actions.size())).run();
		}
	}

	private void lookAround(LocalPlayer player) {
		float range = (float) (double) this.lookRange.get();
		float yaw = player.getYRot() + (this.random.nextFloat() * 2.0F - 1.0F) * range;
		float pitch = Mth.clamp(player.getXRot() * 0.5F + (this.random.nextFloat() * 2.0F - 1.0F) * Math.min(range, 40.0F) * 0.5F, -50.0F, 60.0F);
		this.aim.face(player, yaw, pitch, false);
		this.lookTicks = 20 + this.random.nextInt(30);
	}

	private void step(Minecraft mc, LocalPlayer player) {
		double distance = this.walkDistance.get();
		for (int attempt = 0; attempt < 8; attempt++) {
			double angle = this.random.nextDouble() * Math.PI * 2.0;
			double reach = distance * (0.4 + this.random.nextDouble() * 0.6);
			Vec3 target = this.anchor.add(Math.cos(angle) * reach, 0.0, Math.sin(angle) * reach);
			if (safe(mc, player, target)) {
				this.walkTarget = target;
				this.walkTicks = WALK_TICKS;
				return;
			}
		}
	}

	private static boolean safe(Minecraft mc, LocalPlayer player, Vec3 target) {
		Vec3 from = player.position();
		int samples = Math.max(2, (int) Math.ceil(from.distanceTo(target) * 3.0));
		for (int i = 1; i <= samples; i++) {
			Vec3 point = from.lerp(target, i / (double) samples);
			BlockPos feet = BlockPos.containing(point.x, from.y + 0.01, point.z);
			if (!mc.level.getBlockState(feet).getCollisionShape(mc.level, feet).isEmpty()
					|| !mc.level.getBlockState(feet.above()).getCollisionShape(mc.level, feet.above()).isEmpty()) {
				return false;
			}
			BlockPos below = feet.below();
			if (mc.level.getBlockState(below).getCollisionShape(mc.level, below).isEmpty() || !mc.level.getFluidState(below).isEmpty()
					|| !mc.level.getFluidState(feet).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	public void applyAim() {
		Minecraft mc = Minecraft.getInstance();
		if (isEnabled() && this.lookTicks > 0 && mc.player != null) {
			this.aim.apply(mc, mc.player, 0.6);
		}
	}

	public boolean turning() {
		return isEnabled() && this.lookTicks > 0;
	}

	public Input input(Input current) {
		if (!isEnabled() || this.keys == Input.EMPTY || ModuleManager.get(AutoMove.class).isDriving()) {
			return current;
		}
		return this.keys;
	}
}
