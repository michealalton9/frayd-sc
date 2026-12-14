package com.dev.client.module.movement;

import com.dev.client.hook.Access;
import com.dev.client.module.combat.Hotbar;
import com.dev.client.module.movement.PathStep.Move;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

final class PathWalker {
	private static final int LOOK_AHEAD = 3;
	private static final int SPRINT_JUMP_STEPS = 4;
	private static final int STUCK_TICKS = 60;
	private static final double EDGE = 0.22;
	private static final float BRIDGE_PITCH = 78.0F;
	private static final int MIN_GLANCE_TICKS = 80;
	private static final int MAX_GLANCE_TICKS = 200;

	private final Random random = new Random();
	private List<PathStep> steps = List.of();
	private int index;
	private int stuck;
	private double bestDistance = Double.MAX_VALUE;
	private int reaction;
	private int useCooldown;
	private boolean launched;
	private int glanceIn = 120;
	private int glanceFor;
	private float glanceYaw;
	private float glancePitch;
	private boolean breaking;
	private Control control = Control.NONE;

	void follow(List<PathStep> steps) {
		this.steps = steps;
		this.index = 0;
		resetStep();
	}

	void append(List<PathStep> more) {
		List<PathStep> joined = new ArrayList<>(this.steps.subList(this.index, this.steps.size()));
		joined.addAll(more);
		this.steps = joined;
		this.index = 0;
	}

	void clear(Minecraft mc) {
		this.steps = List.of();
		this.index = 0;
		this.control = Control.NONE;
		stopBreaking(mc);
	}

	boolean done() {
		return this.index >= this.steps.size();
	}

	int remaining() {
		return this.steps.size() - this.index;
	}

	List<PathStep> steps() {
		return this.steps;
	}

	int index() {
		return this.index;
	}

	Control control() {
		return this.control;
	}

	boolean stuck() {
		return this.stuck >= STUCK_TICKS;
	}

	private void resetStep() {
		this.stuck = 0;
		this.bestDistance = Double.MAX_VALUE;
		this.launched = false;
		this.reaction = 1 + this.random.nextInt(3);
	}

	void tick(Minecraft mc, LocalPlayer player, HumanAim aim, boolean lookAround, boolean sprint, boolean sprintJump,
			Predicate<ItemStack> throwaway, Predicate<ItemStack> windCharge) {
		this.control = Control.NONE;
		if (this.useCooldown > 0) {
			this.useCooldown--;
		}
		if (done()) {
			stopBreaking(mc);
			return;
		}
		skipAhead(player);
		if (done()) {
			stopBreaking(mc);
			return;
		}
		PathStep step = this.steps.get(this.index);
		if (arrived(player, step)) {
			this.index++;
			resetStep();
			stopBreaking(mc);
			if (done()) {
				return;
			}
			step = this.steps.get(this.index);
		}
		BlockPos target = nextBreak(mc, step);
		if (target != null) {
			breakBlock(mc, player, aim, step, target);
			return;
		}
		stopBreaking(mc);
		if (step.place() != null && mc.level.getBlockState(step.place()).canBeReplaced()) {
			if (step.move() == Move.PILLAR) {
				pillar(mc, player, aim, step, throwaway);
			} else {
				bridge(mc, player, aim, step, throwaway);
			}
			return;
		}
		if (step.move() == Move.WIND_JUMP && !this.launched) {
			windJump(mc, player, aim, windCharge);
			return;
		}
		walk(mc, player, aim, step, lookAround, sprint, sprintJump);
	}

	private void skipAhead(LocalPlayer player) {
		BlockPos feet = feet(player);
		boolean settled = player.onGround() || player.isInWater();
		for (int i = Math.min(this.steps.size() - 1, this.index + 4); i > this.index; i--) {
			BlockPos from = this.steps.get(i).from();
			if (settled ? from.equals(feet) : airborneOver(player, from, this.steps.get(i - 1))) {
				this.index = i;
				resetStep();
				return;
			}
		}
	}

	private static boolean airborneOver(LocalPlayer player, BlockPos pos, PathStep reaching) {
		if (!flat(reaching.move()) || !reaching.breaks().isEmpty() || reaching.place() != null) {
			return false;
		}
		BlockPos column = BlockPos.containing(player.getX(), pos.getY(), player.getZ());
		double above = player.getY() - pos.getY();
		return column.equals(pos) && above >= -0.1 && above < 1.6;
	}

	private static boolean flat(Move move) {
		return move == Move.TRAVERSE || move == Move.DIAGONAL || move == Move.ASCEND;
	}

	private static BlockPos feet(LocalPlayer player) {
		return BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ());
	}

	private static boolean arrived(LocalPlayer player, PathStep step) {
		boolean settled = player.onGround() || player.isInWater() || step.move() == Move.SWIM_UP;
		if (settled) {
			return feet(player).equals(step.to());
		}
		return airborneOver(player, step.to(), step);
	}

	private static BlockPos nextBreak(Minecraft mc, PathStep step) {
		for (BlockPos pos : step.breaks()) {
			BlockState state = mc.level.getBlockState(pos);
			if (!state.getCollisionShape(mc.level, pos).isEmpty() || state.is(Blocks.COBWEB)) {
				return pos;
			}
		}
		return null;
	}

	private void breakBlock(Minecraft mc, LocalPlayer player, HumanAim aim, PathStep step, BlockPos target) {
		Vec3 point = facePoint(player, target);
		if (player.getEyePosition().distanceTo(point) > player.blockInteractionRange() - 0.3) {
			Vec3 from = Vec3.atBottomCenterOf(step.from());
			steer(player, from, false, false);
			aim.look(player, point, false);
			return;
		}
		aim.look(player, point, true);
		selectTool(mc, player, mc.level.getBlockState(target));
		boolean onTarget = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target);
		if (onTarget && this.reaction-- <= 0) {
			mc.options.keyAttack.setDown(true);
			this.breaking = true;
			if (mc.screen != null && !player.isUsingItem() && mc.hitResult instanceof BlockHitResult hit
					&& mc.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection())) {
				player.swing(InteractionHand.MAIN_HAND);
			}
		} else if (!onTarget) {
			stopBreaking(mc);
		}
		this.control = new Control(false, false, false, false, false, step.move() == Move.DOWN, false);
	}

	private void stopBreaking(Minecraft mc) {
		if (this.breaking) {
			mc.options.keyAttack.setDown(false);
			this.breaking = false;
			if (mc.screen != null && mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
		}
	}

	private void pillar(Minecraft mc, LocalPlayer player, HumanAim aim, PathStep step, Predicate<ItemStack> throwaway) {
		aim.face(player, player.getYRot(), 90.0F, true);
		if (!select(player, throwaway)) {
			return;
		}
		boolean jump = player.onGround() && player.getXRot() > 80.0F;
		BlockPos place = step.place();
		if (!player.onGround() && player.getY() >= place.getY() + 1.0 && this.useCooldown == 0
				&& mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(place.below()) && hit.getDirection() == Direction.UP) {
			Access.startUseItem(mc);
			this.useCooldown = 3;
		}
		this.control = new Control(false, false, false, false, jump, false, false);
	}

	private void bridge(Minecraft mc, LocalPlayer player, HumanAim aim, PathStep step, Predicate<ItemStack> throwaway) {
		Direction d = step.placeFace();
		BlockPos support = step.place().relative(d.getOpposite());
		double along = (player.getX() - (support.getX() + 0.5)) * d.getStepX() + (player.getZ() - (support.getZ() + 0.5)) * d.getStepZ();
		boolean atEdge = along >= EDGE;
		if (atEdge) {
			Vec3 face = Vec3.atCenterOf(support).add(d.getStepX() * 0.5, 0.25, d.getStepZ() * 0.5);
			aim.look(player, face, true);
		} else {
			aim.face(player, d.toYRot() + 180.0F, BRIDGE_PITCH, true);
		}
		if (!select(player, throwaway)) {
			return;
		}
		if (atEdge && this.useCooldown == 0 && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(support)
				&& hit.getDirection() == d) {
			if (this.reaction-- <= 0) {
				Access.startUseItem(mc);
				this.useCooldown = 4;
			}
		}
		Vec3 ahead = Vec3.atBottomCenterOf(support).add(d.getStepX(), 0.0, d.getStepZ());
		Control move = keys(player, ahead.subtract(player.position()), false);
		this.control = atEdge ? new Control(false, false, false, false, false, true, false) : move.withSneak();
	}

	private void windJump(Minecraft mc, LocalPlayer player, HumanAim aim, Predicate<ItemStack> windCharge) {
		aim.face(player, player.getYRot(), 90.0F, true);
		if (!select(player, windCharge)) {
			return;
		}
		boolean ready = player.onGround() && aim.settled(player) && this.useCooldown == 0;
		if (ready) {
			Access.startUseItem(mc);
			this.useCooldown = 10;
			this.launched = true;
		}
		this.control = new Control(false, false, false, false, ready, false, false);
	}

	private void walk(Minecraft mc, LocalPlayer player, HumanAim aim, PathStep step, boolean lookAround, boolean sprint, boolean sprintJump) {
		Vec3 target = Vec3.atBottomCenterOf(step.to());
		double distance = horizontal(player.position(), target);
		if (distance < this.bestDistance - 0.05) {
			this.bestDistance = distance;
			this.stuck = 0;
		} else {
			this.stuck++;
		}
		gaze(player, aim, lookAround);
		boolean jump = false;
		switch (step.move()) {
			case ASCEND, WIND_JUMP -> jump = step.move() == Move.ASCEND && player.onGround() && (player.horizontalCollision || distance < 1.0);
			case SWIM_UP -> jump = true;
			default -> {
			}
		}
		if (player.isInWater() && target.y >= player.getY() - 0.3) {
			jump = true;
		}
		if (!jump && sprintJump && sprint && canSprintJump(mc, player)) {
			jump = true;
		}
		steer(player, target, sprint && step.move() != Move.SWIM_UP, jump);
	}

	private boolean canSprintJump(Minecraft mc, LocalPlayer player) {
		if (!player.onGround() || !player.isSprinting() || player.isInWater() || player.isInLava() || player.onClimbable()
				|| player.isPassenger() || player.horizontalCollision) {
			return false;
		}
		int y = this.steps.get(this.index).from().getY();
		int end = Math.min(this.steps.size(), this.index + SPRINT_JUMP_STEPS);
		if (end - this.index < SPRINT_JUMP_STEPS) {
			return false;
		}
		for (int i = this.index; i < end; i++) {
			PathStep step = this.steps.get(i);
			if (step.move() != Move.TRAVERSE && step.move() != Move.DIAGONAL || !step.breaks().isEmpty() || step.place() != null
					|| step.to().getY() != y) {
				return false;
			}
			BlockPos to = step.to();
			if (!mc.level.getBlockState(to.above(2)).getCollisionShape(mc.level, to.above(2)).isEmpty()
					|| mc.level.getBlockState(to.below()).getCollisionShape(mc.level, to.below()).isEmpty()) {
				return false;
			}
		}
		BlockPos head = feet(player).above(2);
		return mc.level.getBlockState(head).getCollisionShape(mc.level, head).isEmpty();
	}

	private void gaze(LocalPlayer player, HumanAim aim, boolean lookAround) {
		if (lookAround && this.glanceFor > 0) {
			this.glanceFor--;
			aim.face(player, this.glanceYaw, this.glancePitch, false);
			return;
		}
		if (lookAround && --this.glanceIn <= 0) {
			this.glanceIn = MIN_GLANCE_TICKS + this.random.nextInt(MAX_GLANCE_TICKS - MIN_GLANCE_TICKS);
			this.glanceFor = 8 + this.random.nextInt(14);
			this.glanceYaw = player.getYRot() + (this.random.nextBoolean() ? 1 : -1) * (15.0F + this.random.nextFloat() * 25.0F);
			this.glancePitch = Mth.clamp(player.getXRot() + (this.random.nextFloat() - 0.6F) * 25.0F, -30.0F, 45.0F);
		}
		int ahead = Math.min(this.steps.size() - 1, this.index + LOOK_AHEAD);
		BlockPos far = this.steps.get(ahead).to();
		Vec3 point = Vec3.atBottomCenterOf(far).add(0.0, 1.1, 0.0);
		if (horizontal(player.position(), point) < 1.5) {
			point = point.add(Vec3.directionFromRotation(0.0F, player.getYRot()).scale(3.0));
		}
		aim.look(player, point, false);
	}

	private void steer(LocalPlayer player, Vec3 target, boolean sprint, boolean jump) {
		Control keys = keys(player, target.subtract(player.position()), sprint);
		this.control = new Control(keys.forward(), keys.back(), keys.left(), keys.right(), jump, false, keys.sprint());
	}

	static Control keys(LocalPlayer player, Vec3 direction, boolean sprint) {
		if (direction.x * direction.x + direction.z * direction.z < 0.01) {
			return Control.NONE;
		}
		float wanted = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0F;
		float relative = Mth.wrapDegrees(wanted - player.getYRot());
		boolean forward = Math.abs(relative) < 67.5F;
		boolean back = Math.abs(relative) > 112.5F;
		boolean right = relative > 22.5F && relative < 157.5F;
		boolean left = relative < -22.5F && relative > -157.5F;
		return new Control(forward, back, left, right, false, false, sprint && forward);
	}

	private static double horizontal(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	private static Vec3 facePoint(LocalPlayer player, BlockPos pos) {
		Vec3 center = Vec3.atCenterOf(pos);
		Vec3 eyes = player.getEyePosition();
		Direction best = Direction.getApproximateNearest(eyes.x - center.x, eyes.y - center.y, eyes.z - center.z);
		return center.add(best.getStepX() * 0.45, best.getStepY() * 0.45, best.getStepZ() * 0.45);
	}

	static void selectTool(Minecraft mc, LocalPlayer player, BlockState state) {
		Inventory inventory = player.getInventory();
		int best = inventory.getSelectedSlot();
		float bestSpeed = inventory.getSelectedItem().getDestroySpeed(state);
		for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
			ItemStack stack = inventory.getItem(slot);
			float speed = stack.getDestroySpeed(state);
			if (state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state)) {
				speed /= 3.3F;
			}
			if (speed > bestSpeed + 0.01F && (!stack.isDamageableItem() || stack.getMaxDamage() - stack.getDamageValue() > 3)) {
				best = slot;
				bestSpeed = speed;
			}
		}
		Hotbar.select(player, best);
	}

	static boolean select(LocalPlayer player, Predicate<ItemStack> matches) {
		int slot = Hotbar.find(player, matches);
		if (slot == Hotbar.NOT_FOUND) {
			return false;
		}
		Hotbar.select(player, slot);
		return true;
	}

	record Control(boolean forward, boolean back, boolean left, boolean right, boolean jump, boolean sneak, boolean sprint) {
		static final Control NONE = new Control(false, false, false, false, false, false, false);

		Control withSneak() {
			return new Control(this.forward, this.back, this.left, this.right, this.jump, true, false);
		}

		Control withJump() {
			return new Control(this.forward, this.back, this.left, this.right, true, this.sneak, this.sprint);
		}
	}
}
