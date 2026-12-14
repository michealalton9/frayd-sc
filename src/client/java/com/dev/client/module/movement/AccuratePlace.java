package com.dev.client.module.movement;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemFrameItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ScaffoldingBlockItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class AccuratePlace extends Module {
	private final BooleanSetting tools = register(new BooleanSetting("Tools", true));
	private final BooleanSetting buckets = register(new BooleanSetting("Buckets", true));
	private final BooleanSetting armorStands = register(new BooleanSetting("Armor Stands", true));
	private final BooleanSetting itemFrames = register(new BooleanSetting("Item Frames", true));
	private final BooleanSetting spawnEggs = register(new BooleanSetting("Spawn Eggs", true));

	private final List<HitResult> backFill = new ArrayList<>();
	private boolean blocksUse;
	private BlockPos lastSeen;
	private BlockPos lastPlaced;
	private Vec3 lastPlayerPlaced;
	private boolean waitingOnCooldown = true;
	private Vec3 freshPressMouse;
	private InteractionHand hand;

	public AccuratePlace() {
		super("AccuratePlace", Category.PLAYER,
				"Holding use places a block on every new spot your crosshair reaches, however fast you move, with no right-click delay or double placements.");
	}

	@Override
	protected void onDisable() {
		this.blocksUse = false;
		clearHistory();
		this.freshPressMouse = null;
	}

	public boolean blocksVanillaUse() {
		return this.blocksUse && isEnabled();
	}

	public void tick(Minecraft mc) {
		this.blocksUse = false;
		LocalPlayer player = mc.player;
		if (!isEnabled() || mc.hitResult == null || player == null || mc.level == null) {
			return;
		}
		boolean fresh = Access.clickCount(mc.options.keyUse) > 0;
		InteractionHand hand = handInUse(player);
		if (hand == null) {
			return;
		}
		this.hand = hand;
		ItemStack stack = player.getItemInHand(hand);
		if (fresh) {
			clearHistory();
			this.freshPressMouse = mouseRatio(mc);
		}
		if (player.isUsingItem() || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		BlockPos hitPos = hit.getBlockPos();
		Block target = mc.level.getBlockState(hitPos).getBlock();
		if ((target instanceof BaseEntityBlock || target instanceof BedBlock) && !fresh && mc.options.keyUse.isDown()) {
			return;
		}
		if (stack.getItem() instanceof ScaffoldingBlockItem && target instanceof ScaffoldingBlock) {
			return;
		}
		if (target instanceof ComposterBlock && ComposterBlock.COMPOSTABLES.containsKey(stack.getItem())) {
			return;
		}
		if (player.getMainHandItem().getItem() instanceof BoneMealItem && target instanceof BonemealableBlock) {
			return;
		}
		if (!fresh && !mc.options.keyUse.isDown()) {
			return;
		}
		this.blocksUse = true;
		place(mc, player, hit, hitPos, fresh);
		this.lastSeen = hitPos;
	}

	private void place(Minecraft mc, LocalPlayer player, BlockHitResult hit, BlockPos hitPos, boolean fresh) {
		BlockPlaceContext placement = new BlockPlaceContext(new UseOnContext(player, this.hand, hit));
		BlockPos clicked = placement.getClickedPos();
		Direction face = placement.getClickedFace();
		Block oldBlock = mc.level.getBlockState(clicked).getBlock();
		double playerAxis = 0.0;
		double lastPlayerAxis = 0.0;
		double lastPlacedAxis = 0.0;
		if (this.lastPlaced != null && this.lastPlayerPlaced != null) {
			Direction.Axis axis = face.getAxis();
			playerAxis = player.position().get(axis);
			lastPlayerAxis = this.lastPlayerPlaced.get(axis);
			lastPlacedAxis = this.lastPlaced.get(axis);
			if (face == Direction.WEST || face == Direction.NORTH) {
				lastPlacedAxis += 1.0;
			}
		}
		boolean targetFresh = (this.lastSeen == null || !this.lastSeen.equals(hitPos)) && (this.lastPlaced == null || !this.lastPlaced.equals(hitPos))
				|| this.lastPlaced != null && this.lastPlayerPlaced != null && this.lastPlaced.equals(hitPos)
				&& Math.abs(lastPlayerAxis - playerAxis) >= 0.99
				&& Math.abs(lastPlayerAxis - lastPlacedAxis) < Math.abs(playerAxis - lastPlacedAxis);
		Vec3 mouse = mouseRatio(mc);
		boolean mouseMoved = mouse != null && this.freshPressMouse != null && this.freshPressMouse.distanceTo(mouse) >= 0.1;
		boolean onCooldown = this.waitingOnCooldown && Access.rightClickDelay(mc) > 0 && !mouseMoved;
		if (fresh || targetFresh && !onCooldown) {
			if (this.waitingOnCooldown && !fresh) {
				this.waitingOnCooldown = false;
				HitResult current = mc.hitResult;
				for (HitResult previous : this.backFill) {
					mc.hitResult = previous;
					Access.startUseItem(mc);
				}
				this.backFill.clear();
				mc.hitResult = current;
			}
			boolean once = !fresh;
			while (once || mc.options.keyUse.consumeClick()) {
				Access.startUseItem(mc);
				if (!oldBlock.equals(mc.level.getBlockState(clicked).getBlock())) {
					this.lastPlaced = clicked;
					this.lastPlayerPlaced = this.lastPlayerPlaced == null ? player.position() : stepped(player.position(), face);
				}
				once = false;
			}
		} else if (targetFresh) {
			this.backFill.add(mc.hitResult);
		}
	}

	private Vec3 stepped(Vec3 position, Direction face) {
		Vec3 summed = this.lastPlayerPlaced.add(face.getStepX(), face.getStepY(), face.getStepZ());
		return switch (face.getAxis()) {
			case X -> new Vec3(summed.x, position.y, position.z);
			case Y -> new Vec3(position.x, summed.y, position.z);
			case Z -> new Vec3(position.x, position.y, summed.z);
		};
	}

	private void clearHistory() {
		this.lastSeen = null;
		this.lastPlaced = null;
		this.lastPlayerPlaced = null;
		this.waitingOnCooldown = true;
		this.backFill.clear();
	}

	private InteractionHand handInUse(LocalPlayer player) {
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack stack = player.getItemInHand(hand);
			if (!stack.isEmpty() && allowed(stack)) {
				return hand;
			}
		}
		return null;
	}

	private boolean allowed(ItemStack stack) {
		Item item = stack.getItem();
		return item instanceof BlockItem
				|| this.tools.get() && (item instanceof AxeItem || item instanceof ShovelItem || item instanceof HoeItem || item instanceof FlintAndSteelItem)
				|| this.buckets.get() && item instanceof BucketItem
				|| this.armorStands.get() && item instanceof ArmorStandItem
				|| this.itemFrames.get() && item instanceof ItemFrameItem
				|| this.spawnEggs.get() && item instanceof SpawnEggItem;
	}

	private static Vec3 mouseRatio(Minecraft mc) {
		int width = mc.getWindow().getScreenWidth();
		int height = mc.getWindow().getScreenHeight();
		if (width <= 0 || height <= 0) {
			return null;
		}
		return new Vec3(mc.mouseHandler.xpos() / width, mc.mouseHandler.ypos() / height, 0.0);
	}
}
