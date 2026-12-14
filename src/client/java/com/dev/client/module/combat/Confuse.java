package com.dev.client.module.combat;

import com.dev.client.hud.PingTracker;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.other.NotMyFriendlies;
import com.dev.client.module.render.WorldBuffers;
import com.dev.client.module.render.WorldLines;
import com.dev.client.module.render.WorldRenderTypes;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Random;

public class Confuse extends Module {
	private static final double MAX_PREDICTED_SPEED = 2.0;
	private static final double MAX_PREDICTION_TICKS = 10.0;
	private static final int LEVEL_STEPS = 4;
	private static final double LEVEL_STEP = 0.25;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.RANDOM_TP));
	private final NumberSetting delay = register(new NumberSetting("Delay", 3, 0, 20, 1, " ticks"));
	private final NumberSetting radius = register(new NumberSetting("Radius", 6, 0, 15, 1, " blocks"));
	private final EnumSetting<Priority> priority = register(new EnumSetting<>("Priority", Priority.LOWEST_HEALTH));
	private final NumberSetting circleSpeed = register(new NumberSetting("Circle Speed", 10, 1, 180, 1, "°"));
	private final NumberSetting areaDistance = register(new NumberSetting("Area Distance", 3, 1, 15, 0.5, " blocks"));
	private final BooleanSetting moveThroughBlocks = register(new BooleanSetting("Move Through Blocks", false));
	private final BooleanSetting maintainLevel = register(new BooleanSetting("Maintain Level", true));
	private final BooleanSetting movePrediction = register(new BooleanSetting("Move Prediction", true));
	private final BooleanSetting budgetGraphics = register(new BooleanSetting("Budget Graphics", false));
	private final ColorSetting circleColor = register(new ColorSetting("Circle Color", 0xFF00FF00).opaque());

	private final Random random = new Random();
	private int delayWaited;
	private double circleProgress;
	private double addition;
	private Player target;
	private double level = Double.NaN;

	public Confuse() {
		super("Confuse", Category.MOVEMENT, "Teleports you around the nearest enemy to confuse them: randomly, to their other side, or in a circle.");
		this.delay.visibleWhen(() -> this.mode.get() != Mode.CIRCLE);
		this.circleSpeed.visibleWhen(() -> this.mode.get() == Mode.CIRCLE);
		this.areaDistance.visibleWhen(() -> this.mode.get() == Mode.CIRCLE);
		this.circleColor.visibleWhen(this.budgetGraphics::get);
	}

	@Override
	protected void onEnable() {
		this.delayWaited = 0;
		this.circleProgress = 0.0;
		this.addition = 0.0;
		this.target = null;
		this.level = Double.NaN;
	}

	@Override
	protected void onDisable() {
		this.target = null;
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null) {
			this.target = null;
			return;
		}
		boolean maintain = this.maintainLevel.get();
		if (this.target != null && !this.target.isRemoved()) {
			this.level = this.target.getY();
		} else if (player.onGround() || Double.isNaN(this.level)) {
			this.level = player.getY();
		}
		if (maintain && this.target != null && !player.onGround() && player.getY() <= this.level + 0.01) {
			Vec3 motion = player.getDeltaMovement();
			if (motion.y < 0.0) {
				player.setDeltaMovement(motion.x, 0.0, motion.z);
			}
		}
		int wait = this.mode.get() == Mode.CIRCLE ? 0 : this.delay.get().intValue();
		this.delayWaited++;
		if (this.delayWaited < wait) {
			return;
		}
		this.delayWaited = 0;
		this.target = findTarget(mc, player);
		if (this.target == null) {
			return;
		}
		this.level = this.target.getY();
		Vec3 entityPos = predicted(mc, this.target);
		Vec3 playerPos = player.position();
		double range = this.radius.get();
		double halfRange = Math.floor(range / 2.0);
		switch (this.mode.get()) {
			case RANDOM_TP -> {
				double x = this.random.nextDouble() * range - halfRange;
				double z = this.random.nextDouble() * range - halfRange;
				Vec3 goal = entityPos.add(x, 0.0, z);
				if (!maintain && !isAir(mc, goal)) {
					goal = new Vec3(entityPos.x + x, playerPos.y, entityPos.z + z);
				}
				if ((!maintain && !isAir(mc, goal)) || !move(mc, player, goal)) {
					this.delayWaited = wait - 1;
				}
			}
			case SWITCH -> {
				Vec3 diff = entityPos.subtract(playerPos);
				Vec3 offset = new Vec3(Mth.clamp(diff.x, -halfRange, halfRange), Mth.clamp(diff.y, -halfRange, halfRange),
						Mth.clamp(diff.z, -halfRange, halfRange));
				if (!move(mc, player, entityPos.add(offset))) {
					this.delayWaited = wait - 1;
				}
			}
			case CIRCLE -> {
				this.circleProgress += this.circleSpeed.get();
				if (this.circleProgress > 360.0) {
					this.circleProgress -= 360.0;
				}
				double rad = Math.toRadians(this.circleProgress);
				double area = this.areaDistance.get();
				move(mc, player, new Vec3(entityPos.x + Math.sin(rad) * area, playerPos.y, entityPos.z + Math.cos(rad) * area));
			}
		}
	}

	private boolean move(Minecraft mc, LocalPlayer player, Vec3 goal) {
		boolean maintain = this.maintainLevel.get();
		if (maintain) {
			goal = levelGoal(mc, player, goal);
			if (goal == null) {
				return false;
			}
		}
		if (blocked(mc, player, goal)) {
			return false;
		}
		player.absSnapTo(goal.x, goal.y, goal.z);
		if (maintain) {
			Vec3 motion = player.getDeltaMovement();
			if (motion.y < 0.0) {
				player.setDeltaMovement(motion.x, 0.0, motion.z);
			}
		}
		return true;
	}

	private Vec3 levelGoal(Minecraft mc, LocalPlayer player, Vec3 goal) {
		for (int step = 0; step <= LEVEL_STEPS; step++) {
			Vec3 at = new Vec3(goal.x, this.level + step * LEVEL_STEP, goal.z);
			if (mc.level.noCollision(player, player.getBoundingBox().move(at.subtract(player.position())))) {
				return at;
			}
		}
		return null;
	}

	private Vec3 predicted(Minecraft mc, Player other) {
		Vec3 position = other.position();
		if (!this.movePrediction.get()) {
			return position;
		}
		double vx = other.getX() - other.xo;
		double vz = other.getZ() - other.zo;
		if (vx * vx + vz * vz > MAX_PREDICTED_SPEED * MAX_PREDICTED_SPEED) {
			return position;
		}
		double ticks = Math.min(MAX_PREDICTION_TICKS, 1.0 + PingTracker.latency(tabLatency(mc)) / 50.0);
		return new Vec3(position.x + vx * ticks, position.y, position.z + vz * ticks);
	}

	private static int tabLatency(Minecraft mc) {
		PlayerInfo info = mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? 0 : info.getLatency();
	}

	private static boolean isAir(Minecraft mc, Vec3 position) {
		return mc.level.getBlockState(BlockPos.containing(position)).is(Blocks.AIR);
	}

	private boolean blocked(Minecraft mc, LocalPlayer player, Vec3 goal) {
		if (this.moveThroughBlocks.get()) {
			return false;
		}
		BlockHitResult hit = mc.level.clip(new ClipContext(player.position(), goal, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		return hit.getType() != HitResult.Type.MISS || hit.isInside();
	}

	private Player findTarget(Minecraft mc, LocalPlayer self) {
		double range = this.radius.get();
		Comparator<Player> order = switch (this.priority.get()) {
			case LOWEST_DISTANCE -> Comparator.comparingDouble(self::distanceToSqr);
			case HIGHEST_DISTANCE -> Comparator.comparingDouble((Player p) -> self.distanceToSqr(p)).reversed();
			case LOWEST_HEALTH -> Comparator.comparingDouble(Confuse::health);
			case HIGHEST_HEALTH -> Comparator.comparingDouble(Confuse::health).reversed();
			case CLOSEST_ANGLE -> Comparator.comparingDouble(p -> angleTo(self, p));
		};
		return mc.level.players().stream()
				.filter(p -> p != self && p.isAlive() && !p.isSpectator() && !p.isCreative() && !NotMyFriendlies.isFriend(p))
				.filter(p -> self.distanceTo(p) <= range || self.position().distanceTo(predicted(mc, p)) <= range)
				.min(order)
				.orElse(null);
	}

	private static double health(Player player) {
		return player.getHealth() + player.getAbsorptionAmount();
	}

	private static double angleTo(LocalPlayer self, Player other) {
		Vec3 to = other.getBoundingBox().getCenter().subtract(self.getEyePosition());
		double yaw = Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0;
		double pitch = -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
		return Math.abs(Mth.wrapDegrees(yaw - self.getYRot())) + Math.abs(Mth.wrapDegrees(pitch - self.getXRot()));
	}

	public void render(Minecraft mc) {
		Player current = this.target;
		if (!isEnabled() || current == null || mc.level == null || current.isRemoved()) {
			return;
		}
		boolean budget = this.budgetGraphics.get();
		if (!budget) {
			this.addition += 1.0;
			if (this.addition > 360.0) {
				this.addition = 0.0;
			}
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		Vec3 centre = current.getPosition(partialTick).add(0.0, current.getBbHeight() / 2.0, 0.0);
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES);
		PoseStack.Pose pose = WorldBuffers.pose();
		int step = budget ? 7 : 1;
		double area = this.areaDistance.get();
		Vec3 last = null;
		for (int i = 0; i <= 360; i += step) {
			double rad = Math.toRadians(i);
			Vec3 point = centre.add(Math.sin(rad) * area, 0.0, Math.cos(rad) * area);
			if (last != null) {
				int color = budget ? this.circleColor.get() : rainbow(i, this.addition);
				WorldLines.segment(lines, pose, camera, last, point, color);
			}
			last = point;
		}
	}

	private static int rainbow(int i, double addition) {
		double rot = 255.0 * 3.0 * (((i + addition) % 360.0) / 360.0);
		int seed = (int) Math.floor(rot / 255.0);
		double current = rot % 255.0;
		double red = seed == 0 ? current : seed == 1 ? Math.abs(current - 255.0) : 0.0;
		double green = seed == 1 ? current : seed == 2 ? Math.abs(current - 255.0) : 0.0;
		double blue = seed == 2 ? current : seed == 0 ? Math.abs(current - 255.0) : 0.0;
		return 0xFF000000 | (int) red << 16 | (int) green << 8 | (int) blue;
	}

	public enum Mode {
		RANDOM_TP("Random TP"),
		SWITCH("Switch"),
		CIRCLE("Circle");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum Priority {
		LOWEST_DISTANCE("Lowest Distance"),
		HIGHEST_DISTANCE("Highest Distance"),
		LOWEST_HEALTH("Lowest Health"),
		HIGHEST_HEALTH("Highest Health"),
		CLOSEST_ANGLE("Closest Angle");

		private final String label;

		Priority(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
