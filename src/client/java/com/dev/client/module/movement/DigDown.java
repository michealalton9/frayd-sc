package com.dev.client.module.movement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class DigDown {
	private static final int LAVA_CHECK = 4;
	private static final long GIVE_UP_MILLIS = 30_000L;

	private boolean holding;
	private BlockPos mining;
	private long miningSince;
	private PathWalker.Control control = PathWalker.Control.NONE;
	private String problem;

	PathWalker.Control control() {
		return this.control;
	}

	String problem() {
		return this.problem;
	}

	void tick(Minecraft mc, LocalPlayer player, HumanAim aim) {
		this.control = PathWalker.Control.NONE;
		this.problem = null;
		if (!player.onGround() && !player.isInWater()) {
			aim.face(player, player.getYRot(), 90.0F, true);
			return;
		}
		BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ());
		BlockPos below = feet.below();
		BlockState state = mc.level.getBlockState(below);
		if (state.getCollisionShape(mc.level, below).isEmpty()) {
			aim.face(player, player.getYRot(), 90.0F, true);
			this.control = PathWalker.keys(player, Vec3.atBottomCenterOf(feet).subtract(player.position()), false);
			return;
		}
		if (state.getDestroySpeed(mc.level, below) < 0.0F) {
			fail(mc, "can't break " + state.getBlock().getName().getString() + " below");
			return;
		}
		if (lavaUnder(mc, below)) {
			fail(mc, "lava below");
			return;
		}
		if (!below.equals(this.mining)) {
			this.mining = below;
			this.miningSince = System.currentTimeMillis();
		} else if (System.currentTimeMillis() - this.miningSince > GIVE_UP_MILLIS) {
			fail(mc, state.getBlock().getName().getString() + " below won't break");
			return;
		}
		aim.look(player, new Vec3(below.getX() + 0.5, below.getY() + 1.0, below.getZ() + 0.5), true);
		PathWalker.selectTool(mc, player, state);
		BlockPos aimed = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
		if (below.equals(aimed) || this.holding && aimed == null) {
			hold(mc, player);
		} else if (aimed != null) {
			release(mc);
		}
	}

	private void hold(Minecraft mc, LocalPlayer player) {
		mc.options.keyAttack.setDown(true);
		this.holding = true;
		if (mc.screen != null && !player.isUsingItem() && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
				&& mc.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection())) {
			player.swing(InteractionHand.MAIN_HAND);
		}
	}

	void release(Minecraft mc) {
		if (this.holding) {
			mc.options.keyAttack.setDown(false);
			this.holding = false;
			if (mc.screen != null && mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
		}
		this.mining = null;
	}

	private void fail(Minecraft mc, String reason) {
		release(mc);
		this.problem = reason;
	}

	private static boolean lavaUnder(Minecraft mc, BlockPos below) {
		BlockPos pos = below.below();
		for (int i = 0; i < LAVA_CHECK; i++, pos = pos.below()) {
			BlockState state = mc.level.getBlockState(pos);
			if (state.getFluidState().is(FluidTags.LAVA)) {
				return true;
			}
			if (!state.getCollisionShape(mc.level, pos).isEmpty()) {
				return false;
			}
		}
		return false;
	}
}
