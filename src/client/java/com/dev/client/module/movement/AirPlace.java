package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.render.WorldBuffers;
import com.dev.client.module.render.WorldLines;
import com.dev.client.module.render.WorldRenderTypes;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public class AirPlace extends Module {
	public enum ShapeMode {
		LINES,
		SIDES,
		BOTH;

		@Override
		public String toString() {
			return switch (this) {
				case LINES -> "Lines";
				case SIDES -> "Sides";
				case BOTH -> "Both";
			};
		}
	}

	private final BooleanSetting render = register(new BooleanSetting("Render", true));
	private final EnumSetting<ShapeMode> shapeMode = register(new EnumSetting<>("Shape Mode", ShapeMode.BOTH));
	private final ColorSetting sideColor = register(new ColorSetting("Side Color", 0x0ACC0000));
	private final ColorSetting lineColor = register(new ColorSetting("Line Color", 0xFFCC0000));
	private final HeaderSetting rangeHeader = register(new HeaderSetting("Range"));
	private final BooleanSetting customRange = register(new BooleanSetting("Custom Range", false));
	private final NumberSetting range = register(new NumberSetting("Range", 5, 0, 6, 0.1, " blocks"));

	public AirPlace() {
		super("AirPlace", Category.PLAYER, "Places a block where your crosshair is pointing, even in mid-air.");
		this.shapeMode.visibleWhen(this.render::get);
		this.sideColor.visibleWhen(() -> this.render.get() && this.shapeMode.get() != ShapeMode.LINES);
		this.lineColor.visibleWhen(() -> this.render.get() && this.shapeMode.get() != ShapeMode.SIDES);
		this.range.visibleWhen(this.customRange::get);
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		Entity camera = mc.getCameraEntity();
		if (!isEnabled() || player == null || mc.level == null || mc.gameMode == null || camera == null
				|| mc.screen != null || !mc.options.keyUse.isDown() || !holdsPlaceable(player)) {
			return;
		}
		if (!(camera.pick(reach(player), 1.0F, false) instanceof BlockHitResult hit)) {
			return;
		}
		place(mc, player, hit.getBlockPos());
	}

	public void render(Minecraft mc) {
		LocalPlayer player = mc.player;
		Entity viewer = mc.getCameraEntity();
		if (!isEnabled() || !this.render.get() || player == null || mc.level == null || viewer == null || !holdsPlaceable(player)) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		if (!(viewer.pick(reach(player), partialTick, false) instanceof BlockHitResult hit)
				|| !mc.level.getBlockState(hit.getBlockPos()).canBeReplaced()) {
			return;
		}
		AABB box = new AABB(hit.getBlockPos());
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		if (this.shapeMode.get() != ShapeMode.LINES) {
			WorldLines.filledBox(WorldBuffers.get().getBuffer(WorldRenderTypes.QUADS_SEE_THROUGH), pose, camera, box, this.sideColor.get());
		}
		if (this.shapeMode.get() != ShapeMode.SIDES) {
			WorldLines.box(WorldBuffers.get().getBuffer(WorldRenderTypes.LINES_SEE_THROUGH), pose, camera, box, this.lineColor.get());
		}
	}

	private double reach(LocalPlayer player) {
		return this.customRange.get() ? this.range.get() : player.blockInteractionRange();
	}

	private static boolean holdsPlaceable(LocalPlayer player) {
		Item item = player.getMainHandItem().getItem();
		return item instanceof BlockItem || item instanceof SpawnEggItem;
	}

	private static void place(Minecraft mc, LocalPlayer player, BlockPos pos) {
		Block block = player.getMainHandItem().getItem() instanceof BlockItem blockItem ? blockItem.getBlock() : Blocks.OBSIDIAN;
		if (!mc.level.isInWorldBounds(pos) || !mc.level.getBlockState(pos).canBeReplaced()
				|| !mc.level.isUnobstructed(block.defaultBlockState(), pos, CollisionContext.empty())) {
			return;
		}
		Vec3 hitPos = Vec3.atCenterOf(pos);
		BlockPos clicked;
		Direction side = placeSide(mc, pos);
		if (side == null) {
			side = Direction.UP;
			clicked = pos;
		} else {
			clicked = pos.relative(side);
			hitPos = hitPos.add(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5);
		}
		BlockHitResult target = new BlockHitResult(hitPos, side.getOpposite(), clicked, false);
		ClientInput input = player.input;
		Input keys = input.keyPresses;
		input.keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), keys.jump(), false, keys.sprint());
		InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, target);
		if (result.consumesAction()) {
			player.swing(InteractionHand.MAIN_HAND);
		}
		input.keyPresses = new Input(input.keyPresses.forward(), input.keyPresses.backward(), input.keyPresses.left(),
				input.keyPresses.right(), input.keyPresses.jump(), keys.shift(), input.keyPresses.sprint());
	}

	private static Direction placeSide(Minecraft mc, BlockPos pos) {
		for (Direction side : Direction.values()) {
			BlockState state = mc.level.getBlockState(pos.relative(side));
			if (state.isAir() || clickable(state.getBlock()) || !state.getFluidState().isEmpty()) {
				continue;
			}
			return side;
		}
		return null;
	}

	private static boolean clickable(Block block) {
		return block instanceof CraftingTableBlock || block instanceof AnvilBlock || block instanceof ButtonBlock
				|| block instanceof BasePressurePlateBlock || block instanceof BaseEntityBlock || block instanceof BedBlock
				|| block instanceof FenceGateBlock || block instanceof DoorBlock || block instanceof NoteBlock
				|| block instanceof TrapDoorBlock;
	}
}
