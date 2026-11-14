package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class Step extends Module {
	private static final float STEP_HEIGHT = 1.0F;
	private static final double MAX_JUMP = 1.25;
	private static final double JUMP_DISTANCE = 0.25;
	private static final double LOOK_TICKS = 12.0;

	public enum Mode {
		NORMAL,
		AUTO_JUMP;

		@Override
		public String toString() {
			return this == NORMAL ? "Normal" : "Auto Jump";
		}
	}

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.NORMAL));
	private final HeaderSetting header = register(new HeaderSetting("Auto Jump"));
	private final BooleanSetting jumpEarly = register(new BooleanSetting("Jump Early", true));
	private final BooleanSetting facingOnly = register(new BooleanSetting("Facing Only", true));
	private final BooleanSetting skipSteppable = register(new BooleanSetting("Skip Steppable", true));
	private final BooleanSetting safeLanding = register(new BooleanSetting("Safe Landing", true));
	private final BooleanSetting notSneaking = register(new BooleanSetting("Not While Sneaking", true));
	private final BooleanSetting notUsing = register(new BooleanSetting("Not While Using", true));

	public Step() {
		super("Step", Category.MOVEMENT, "Walk straight up a block without jumping, or a smarter auto jump.");
		this.header.visibleWhen(() -> this.mode.get() == Mode.AUTO_JUMP);
		this.jumpEarly.visibleWhen(() -> this.mode.get() == Mode.AUTO_JUMP);
		this.facingOnly.visibleWhen(() -> this.mode.get() == Mode.AUTO_JUMP);
		this.skipSteppable.visibleWhen(() -> this.mode.get() == Mode.AUTO_JUMP);
		this.safeLanding.visibleWhen(() -> this.mode.get() == Mode.AUTO_JUMP);
		this.notSneaking.visibleWhen(() -> this.mode.get() == Mode.AUTO_JUMP);
		this.notUsing.visibleWhen(() -> this.mode.get() == Mode.AUTO_JUMP);
	}

	public float maxUpStep(float original, LocalPlayer player) {
		if (!isEnabled() || this.mode.get() != Mode.NORMAL || !canStep(player)) {
			return original;
		}
		return Math.max(original, STEP_HEIGHT);
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.screen != null || this.mode.get() != Mode.AUTO_JUMP) {
			return;
		}
		if (!player.onGround() || !canStep(player)) {
			return;
		}
		if (this.notSneaking.get() && player.isShiftKeyDown()) {
			return;
		}
		if (this.notUsing.get() && player.isUsingItem()) {
			return;
		}
		Vec3 direction = heading(player);
		if (direction == null) {
			return;
		}
		AABB box = player.getBoundingBox();
		ClientLevel level = mc.level;
		double look = this.jumpEarly.get() ? JUMP_DISTANCE + horizontalSpeed(player) * LOOK_TICKS : JUMP_DISTANCE;
		if (level.noCollision(player, box.move(direction.x * look, 0.0, direction.z * look))) {
			return;
		}
		double contact = contact(level, player, box, direction, look);
		Vec3 into = direction.scale(contact + 0.05);
		double rise = -1.0;
		for (double h = 0.5; h <= MAX_JUMP + 1.0E-4; h += 0.125) {
			if (level.noCollision(player, box.move(into.x, h, into.z))) {
				rise = h;
				break;
			}
		}
		if (rise < 0.0) {
			return;
		}
		if (this.skipSteppable.get() && rise <= player.maxUpStep() + 1.0E-4) {
			return;
		}
		if (this.safeLanding.get() && !safeLanding(level, player, direction, rise, contact)) {
			return;
		}
		if (this.jumpEarly.get()) {
			double top = box.minY + rise - 0.125;
			if (JumpArc.clears(player, level, 0, top)) {
				if (JumpArc.clears(player, level, 2, top)) {
					return;
				}
			} else if (contact > JUMP_DISTANCE) {
				return;
			}
		}
		player.jumpFromGround();
	}

	private Vec3 heading(LocalPlayer player) {
		double speed = horizontalSpeed(player);
		if (speed > 0.03) {
			Vec3 motion = player.getDeltaMovement();
			return new Vec3(motion.x, 0.0, motion.z).normalize();
		}
		if (this.facingOnly.get()) {
			return null;
		}
		return Ledge.inputDirection(player, player.input.getMoveVector().x, player.input.getMoveVector().y);
	}

	private static double horizontalSpeed(LocalPlayer player) {
		Vec3 motion = player.getDeltaMovement();
		return Math.sqrt(motion.x * motion.x + motion.z * motion.z);
	}

	private static double contact(ClientLevel level, LocalPlayer player, AABB box, Vec3 direction, double reach) {
		double free = 0.0;
		double blocked = reach;
		for (int i = 0; i < 8; i++) {
			double mid = (free + blocked) / 2.0;
			if (level.noCollision(player, box.move(direction.x * mid, 0.0, direction.z * mid))) {
				free = mid;
			} else {
				blocked = mid;
			}
		}
		return free;
	}

	private static boolean safeLanding(ClientLevel level, LocalPlayer player, Vec3 direction, double rise, double contact) {
		double ahead = player.getBbWidth() / 2.0 + contact + 0.3;
		double landX = player.getX() + direction.x * ahead;
		double landZ = player.getZ() + direction.z * ahead;
		double landY = player.getBoundingBox().minY + rise;
		BlockPos feet = BlockPos.containing(landX, landY + 0.1, landZ);
		BlockPos support = feet.below();
		if (level.getBlockState(support).getCollisionShape(level, support).isEmpty()) {
			return false;
		}
		return !hazard(level.getBlockState(support)) && !hazard(level.getBlockState(feet)) && !hazard(level.getBlockState(feet.above()));
	}

	private static boolean hazard(BlockState state) {
		if (state.getFluidState().is(FluidTags.LAVA)) {
			return true;
		}
		return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.MAGMA_BLOCK)
				|| state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.CACTUS)
				|| state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POINTED_DRIPSTONE);
	}

	private static boolean canStep(LocalPlayer player) {
		return !player.getAbilities().flying && !player.isFallFlying() && !player.isPassenger() && !player.onClimbable();
	}
}
