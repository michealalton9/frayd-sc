package com.dev.client.module.other;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.function.Predicate;

public class NoFall extends Module {
	private static final double PACKET_MIN_FALL_SPEED = -0.5;
	private static final double PLACE_REACH = 5.0;
	private static final int PICKUP_TICKS = 20;
	private static final int OFFHAND = -2;
	private static final int NOT_FOUND = -1;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.PACKET));
	private final EnumSetting<PlacedItem> placedItem = register(new EnumSetting<>("Placed Item", PlacedItem.BUCKET));
	private final EnumSetting<PlaceMode> airPlaceMode = register(new EnumSetting<>("Air Place Mode", PlaceMode.BEFORE_DEATH));
	private final BooleanSetting anchor = register(new BooleanSetting("Anchor", true));
	private final BooleanSetting antiBounce = register(new BooleanSetting("Anti Bounce", true));
	private final BooleanSetting pauseOnMace = register(new BooleanSetting("Pause On Mace", true));

	private boolean placedWater;
	private BlockPos targetPos;
	private int timer;
	private int previousSlot = NOT_FOUND;

	public NoFall() {
		super("NoFall", Category.MOVEMENT, "Cancels fall damage.");
		this.placedItem.visibleWhen(() -> this.mode.get() == Mode.PLACE);
		this.airPlaceMode.visibleWhen(() -> this.mode.get() == Mode.AIR_PLACE);
		this.anchor.visibleWhen(() -> this.mode.get() != Mode.PACKET);
	}

	@Override
	protected void onEnable() {
		this.placedWater = false;
	}

	public void onMovePacket(ServerboundMovePlayerPacket packet) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (!isEnabled() || player == null || this.mode.get() != Mode.PACKET || player.getAbilities().instabuild || paused(player)) {
			return;
		}
		if (player.isFallFlying() || player.getDeltaMovement().y > PACKET_MIN_FALL_SPEED) {
			return;
		}
		Access.setOnGround(packet, true);
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null) {
			return;
		}
		if (this.timer > PICKUP_TICKS) {
			this.placedWater = false;
			this.timer = 0;
		}
		if (player.getAbilities().instabuild || paused(player)) {
			return;
		}

		if (this.mode.get() == Mode.AIR_PLACE) {
			if (!this.airPlaceMode.get().shouldPlace(player)) {
				return;
			}
			if (this.anchor.get()) {
				centerPlayer(player);
			}
			rotateServerSide(player, player.getYRot(), 90.0F);
			Vec3 motion = player.getDeltaMovement();
			player.setDeltaMovement(motion.x, 0.0, motion.z);
			place(mc, player.blockPosition().below(), find(player, stack -> stack.getItem() instanceof BlockItem), false);
			player.setDeltaMovement(player.getDeltaMovement().x, motion.y, player.getDeltaMovement().z);
		} else if (this.mode.get() == Mode.PLACE) {
			PlacedItem placed = mc.level.environmentAttributes().getDimensionValue(EnvironmentAttributes.WATER_EVAPORATES)
					&& this.placedItem.get() == PlacedItem.BUCKET ? PlacedItem.POWDER_SNOW : this.placedItem.get();
			if (player.fallDistance > 3 && !isAboveWater(mc, player)) {
				int slot = find(player, stack -> stack.is(placed.item));
				if (slot == NOT_FOUND) {
					return;
				}
				if (this.anchor.get()) {
					centerPlayer(player);
				}
				BlockHitResult ground = mc.level.clip(new ClipContext(player.position(), player.position().subtract(0.0, PLACE_REACH, 0.0),
						ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
				if (ground.getType() == HitResult.Type.BLOCK) {
					this.targetPos = ground.getBlockPos().above();
					if (placed == PlacedItem.BUCKET) {
						useItem(mc, slot, true, this.targetPos, true);
					} else {
						useItem(mc, slot, placed == PlacedItem.POWDER_SNOW, this.targetPos, false);
					}
				}
			}

			if (this.placedWater) {
				this.timer++;
				if (player.getInBlockState().getBlock() == placed.block) {
					useItem(mc, find(player, stack -> stack.is(Items.BUCKET)), false, this.targetPos, true);
				} else if (mc.level.getBlockState(player.blockPosition().below()).getBlock() == Blocks.POWDER_SNOW
						&& player.fallDistance == 0 && placed.block == Blocks.POWDER_SNOW) {
					useItem(mc, find(player, stack -> stack.is(Items.BUCKET)), false, this.targetPos.below(), true);
				}
			}
		}
	}

	public boolean cancelBounce() {
		return isEnabled() && this.antiBounce.get();
	}

	private boolean paused(LocalPlayer player) {
		return this.pauseOnMace.get() && player.getMainHandItem().getItem() instanceof MaceItem;
	}

	private void useItem(Minecraft mc, int slot, boolean placedWater, BlockPos pos, boolean useItem) {
		if (slot == NOT_FOUND) {
			return;
		}
		LocalPlayer player = mc.player;
		if (useItem) {
			Vec3 center = Vec3.atCenterOf(pos);
			player.setYRot(yawTo(player, center));
			player.setXRot(pitchTo(player, center));
			rotateServerSide(player, player.getYRot(), player.getXRot());
			if (slot == OFFHAND) {
				mc.gameMode.useItem(player, InteractionHand.OFF_HAND);
			} else {
				swap(mc, slot);
				mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
				swapBack(mc);
			}
		} else {
			place(mc, pos, slot, true);
		}
		this.placedWater = placedWater;
	}

	private void place(Minecraft mc, BlockPos pos, int slot, boolean rotate) {
		LocalPlayer player = mc.player;
		if (slot == NOT_FOUND) {
			return;
		}
		InteractionHand hand = slot == OFFHAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		ItemStack stack = slot == OFFHAND ? player.getOffhandItem() : player.getInventory().getItem(slot);
		Block block = stack.getItem() instanceof BlockItem blockItem ? blockItem.getBlock() : Blocks.OBSIDIAN;
		if (!canPlace(mc, pos, block)) {
			return;
		}

		Vec3 hitPos = Vec3.atCenterOf(pos);
		Direction side = placeSide(mc, pos);
		BlockPos neighbor;
		if (side == null) {
			side = Direction.UP;
			neighbor = pos;
		} else {
			neighbor = pos.relative(side);
			hitPos = hitPos.add(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5);
		}
		BlockHitResult hit = new BlockHitResult(hitPos, side.getOpposite(), neighbor, false);

		if (rotate) {
			rotateServerSide(player, yawTo(player, hitPos), pitchTo(player, hitPos));
		}
		if (slot != OFFHAND) {
			swap(mc, slot);
		}
		boolean wasSneaking = player.isShiftKeyDown();
		player.setShiftKeyDown(false);
		if (mc.gameMode.useItemOn(player, hand, hit).consumesAction()) {
			player.swing(hand);
		}
		player.setShiftKeyDown(wasSneaking);
		if (slot != OFFHAND) {
			swapBack(mc);
		}
	}

	private static boolean canPlace(Minecraft mc, BlockPos pos, Block block) {
		return Level.isInSpawnableBounds(pos) && mc.level.getBlockState(pos).canBeReplaced()
				&& mc.level.isUnobstructed(block.defaultBlockState(), pos, CollisionContext.empty());
	}

	private static Direction placeSide(Minecraft mc, BlockPos pos) {
		Vec3 look = Vec3.atCenterOf(pos).subtract(mc.player.getEyePosition());
		double best = -Double.MAX_VALUE;
		Direction bestSide = null;
		for (Direction side : Direction.values()) {
			BlockState state = mc.level.getBlockState(pos.relative(side));
			if (state.isAir() || isClickable(state.getBlock()) || !state.getFluidState().isEmpty()) {
				continue;
			}
			double relevancy = side.getAxis().choose(look.x, look.y, look.z) * side.getAxisDirection().getStep();
			if (relevancy > best) {
				best = relevancy;
				bestSide = side;
			}
		}
		return bestSide;
	}

	private static boolean isClickable(Block block) {
		return block instanceof CraftingTableBlock || block instanceof AnvilBlock || block instanceof LoomBlock
				|| block instanceof CartographyTableBlock || block instanceof GrindstoneBlock || block instanceof StonecutterBlock
				|| block instanceof ButtonBlock || block instanceof BasePressurePlateBlock || block instanceof BaseEntityBlock
				|| block instanceof BedBlock || block instanceof FenceGateBlock || block instanceof DoorBlock;
	}

	private static boolean isAboveWater(Minecraft mc, LocalPlayer player) {
		BlockPos.MutableBlockPos pos = player.blockPosition().mutable();
		int bottom = mc.level.getMinY();
		while (pos.getY() > bottom) {
			BlockState state = mc.level.getBlockState(pos);
			if (state.blocksMotion()) {
				break;
			}
			Fluid fluid = state.getFluidState().getType();
			if (fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER) {
				return true;
			}
			pos.move(0, -1, 0);
		}
		return false;
	}

	private static int find(LocalPlayer player, Predicate<ItemStack> matches) {
		if (matches.test(player.getOffhandItem())) {
			return OFFHAND;
		}
		Inventory inventory = player.getInventory();
		if (matches.test(inventory.getSelectedItem())) {
			return inventory.getSelectedSlot();
		}
		for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
			if (matches.test(inventory.getItem(slot))) {
				return slot;
			}
		}
		return NOT_FOUND;
	}

	private void swap(Minecraft mc, int slot) {
		if (this.previousSlot == NOT_FOUND) {
			this.previousSlot = mc.player.getInventory().getSelectedSlot();
		}
		select(mc, slot);
	}

	private void swapBack(Minecraft mc) {
		if (this.previousSlot != NOT_FOUND) {
			select(mc, this.previousSlot);
			this.previousSlot = NOT_FOUND;
		}
	}

	private static void select(Minecraft mc, int slot) {
		mc.player.getInventory().setSelectedSlot(slot);
		Access.ensureHasSentCarriedItem(mc.gameMode);
	}

	private static void centerPlayer(LocalPlayer player) {
		player.setPos(Mth.floor(player.getX()) + 0.5, player.getY(), Mth.floor(player.getZ()) + 0.5);
		player.connection.send(new ServerboundMovePlayerPacket.Pos(player.getX(), player.getY(), player.getZ(),
				player.onGround(), player.horizontalCollision));
	}

	private static void rotateServerSide(LocalPlayer player, float yaw, float pitch) {
		player.connection.send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, player.onGround(), player.horizontalCollision));
		Access.setRotationLast(player, yaw, pitch);
	}

	private static float yawTo(LocalPlayer player, Vec3 target) {
		float yaw = (float) Math.toDegrees(Math.atan2(target.z - player.getZ(), target.x - player.getX())) - 90.0F;
		return player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot());
	}

	private static float pitchTo(LocalPlayer player, Vec3 target) {
		double dx = target.x - player.getX();
		double dy = target.y - player.getEyeY();
		double dz = target.z - player.getZ();
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		return player.getXRot() + Mth.wrapDegrees(pitch - player.getXRot());
	}

	public enum Mode {
		PACKET("Packet"),
		AIR_PLACE("Air Place"),
		PLACE("Place");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum PlacedItem {
		BUCKET("Bucket", Items.WATER_BUCKET, Blocks.WATER),
		POWDER_SNOW("Powder Snow", Items.POWDER_SNOW_BUCKET, Blocks.POWDER_SNOW),
		HAY_BALE("Hay Bale", Items.HAY_BLOCK, Blocks.HAY_BLOCK),
		COBWEB("Cobweb", Items.COBWEB, Blocks.COBWEB),
		SLIME_BLOCK("Slime Block", Items.SLIME_BLOCK, Blocks.SLIME_BLOCK);

		private final String label;
		private final Item item;
		private final Block block;

		PlacedItem(String label, Item item, Block block) {
			this.label = label;
			this.item = item;
			this.block = block;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum PlaceMode {
		BEFORE_DAMAGE("Before Damage"),
		BEFORE_DEATH("Before Death");

		private final String label;

		PlaceMode(String label) {
			this.label = label;
		}

		boolean shouldPlace(LocalPlayer player) {
			double fall = player.fallDistance;
			return this == BEFORE_DAMAGE ? fall > 2 : fall > Math.max(player.getHealth() + player.getAbsorptionAmount(), 2);
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
