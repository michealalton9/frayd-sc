package com.dev.client.module.movement;

import com.dev.client.gui.FraydScreens;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.ToggleNotifications;
import com.dev.client.module.combat.Hotbar;
import com.dev.client.module.render.WorldBuffers;
import com.dev.client.module.render.WorldLines;
import com.dev.client.module.render.WorldRenderTypes;
import com.dev.client.setting.BlockListSetting;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.Setting;
import com.dev.client.setting.TextSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Excavator extends Module {
	private static final int AXIS_X = 0xFFFF4040;
	private static final int AXIS_Y = 0xFF40FF40;
	private static final int AXIS_Z = 0xFF4080FF;
	private static final int MAX_SPAN = 512;
	private static final long MAX_VOLUME = 4_000_000L;
	private static final int RESCAN_TICKS = 5;
	private static final int CHECKED_CANDIDATES = 48;
	private static final long GIVE_UP_MILLIS = 20_000L;
	private static final int WALK_ATTEMPTS = 3;
	private static final double UNDER_FEET_PENALTY = 3.0;
	private static final double APPROACH_START = 3.0;
	private static final double APPROACH_STOP = 2.0;
	private static final double LOCAL_WALK = 10.0;
	private static final int MAX_DROP = 3;

	private final HeaderSetting selectionHeader = register(new HeaderSetting("Selection"));
	private final TextSetting pos1X = register(new TextSetting("Pos 1 X", "", 9));
	private final TextSetting pos1Y = register(new TextSetting("Pos 1 Y", "", 9));
	private final TextSetting pos1Z = register(new TextSetting("Pos 1 Z", "", 9));
	private final ButtonSetting setPos1 = register(new ButtonSetting("Set Pos 1", () -> setPos(1)));
	private final TextSetting pos2X = register(new TextSetting("Pos 2 X", "", 9));
	private final TextSetting pos2Y = register(new TextSetting("Pos 2 Y", "", 9));
	private final TextSetting pos2Z = register(new TextSetting("Pos 2 Z", "", 9));
	private final ButtonSetting setPos2 = register(new ButtonSetting("Set Pos 2", () -> setPos(2)));
	private final ButtonSetting clear = register(new ButtonSetting("Clear Selection", this::clearSelection));
	private final HeaderSetting lookHeader = register(new HeaderSetting("Look"));
	private final BooleanSetting showSelection = register(new BooleanSetting("Show Selection", true));
	private final BooleanSetting axisColors = register(new BooleanSetting("Axis Colors", true));
	private final ColorSetting lineColor = register(new ColorSetting("Line Color", 0xFFFFFFFF));
	private final ColorSetting fillColor = register(new ColorSetting("Fill Color", 0x2233AAFF));
	private final ColorSetting pos1Color = register(new ColorSetting("Pos 1 Color", 0xFFFF5555));
	private final ColorSetting pos2Color = register(new ColorSetting("Pos 2 Color", 0xFF5599FF));
	private final NumberSetting lineWidth = register(new NumberSetting("Line Width", 2, 0.5, 5, 0.5, ""));
	private final BooleanSetting throughWalls = register(new BooleanSetting("Through Walls", true));
	private final HeaderSetting miningHeader = register(new HeaderSetting("Mining"));
	private final ButtonSetting start = register(new ButtonSetting("Start", this::start));
	private final ButtonSetting stop = register(new ButtonSetting("Stop", () -> stop("stopped")));
	private final BooleanSetting walkToBlocks = register(new BooleanSetting("Walk To Blocks", true));
	private final BooleanSetting skipBlockEntities = register(new BooleanSetting("Skip Block Entities", true));
	private final BooleanSetting avoidLava = register(new BooleanSetting("Avoid Lava", true));
	private final BlockListSetting ignoreBlocks = register(new BlockListSetting("Ignore Blocks", Set.of()));
	private final NumberSetting minDurability = register(new NumberSetting("Min Durability", 5, 0, 100, 1, ""));
	private final NumberSetting stopBelowHealth = register(new NumberSetting("Stop Below Health", 10, 0, 19, 1, " HP"));

	private final HumanAim aim = new HumanAim();
	private final Set<BlockPos> skipped = new HashSet<>();
	private final Map<BlockPos, Integer> walkFails = new HashMap<>();
	private boolean running;
	private List<BlockPos> layerBlocks = List.of();
	private BlockPos unloaded;
	private int rescanIn;
	private BlockPos mining;
	private long miningSince;
	private boolean holding;
	private boolean aiming;
	private BlockPos walkGoal;
	private boolean walkIssued;
	private boolean approaching;
	private Input keys = Input.EMPTY;

	public Excavator() {
		super("Excavator", Category.PLAYER,
				"Mines out a selected box for you. Set two corners with Set Pos 1/2, /excavate pos1 and pos2, or by typing coordinates, "
						+ "then press Start.");
		this.minDurability.displayAs(value -> value == 0 ? "Off" : String.valueOf((int) value));
		this.lineColor.visibleWhen(() -> this.showSelection.get() && !this.axisColors.get());
		for (Setting<?> setting : List.<Setting<?>>of(this.axisColors, this.fillColor, this.pos1Color, this.pos2Color, this.lineWidth, this.throughWalls)) {
			setting.visibleWhen(this.showSelection::get);
		}
	}

	@Override
	protected void onDisable() {
		stopQuietly();
	}

	public void reset() {
		stopQuietly();
	}

	public boolean isRunning() {
		return isEnabled() && this.running;
	}

	public boolean blocksMouse() {
		return isRunning() && this.aiming;
	}

	public void setPos(int which) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		BlockPos pos = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
				? hit.getBlockPos() : player.blockPosition().below();
		if (which == 1) {
			write(this.pos1X, this.pos1Y, this.pos1Z, pos);
		} else {
			write(this.pos2X, this.pos2Y, this.pos2Z, pos);
		}
		if (!isEnabled()) {
			setEnabled(true);
		}
		AABB box = selection();
		String size = box == null ? "" : ", selection " + describeSize();
		ToggleNotifications.info("Excavator: Pos " + which + " set to " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + size);
	}

	public void clearSelection() {
		stopQuietly();
		for (TextSetting setting : List.of(this.pos1X, this.pos1Y, this.pos1Z, this.pos2X, this.pos2Y, this.pos2Z)) {
			setting.set("");
		}
	}

	private static void write(TextSetting x, TextSetting y, TextSetting z, BlockPos pos) {
		x.set(String.valueOf(pos.getX()));
		y.set(String.valueOf(pos.getY()));
		z.set(String.valueOf(pos.getZ()));
	}

	private static Integer parse(TextSetting setting) {
		try {
			return Integer.parseInt(setting.get().trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private BlockPos pos1() {
		return pos(this.pos1X, this.pos1Y, this.pos1Z);
	}

	private BlockPos pos2() {
		return pos(this.pos2X, this.pos2Y, this.pos2Z);
	}

	private static BlockPos pos(TextSetting xs, TextSetting ys, TextSetting zs) {
		Integer x = parse(xs);
		Integer y = parse(ys);
		Integer z = parse(zs);
		return x == null || y == null || z == null ? null : new BlockPos(x, y, z);
	}

	private AABB selection() {
		BlockPos a = pos1();
		BlockPos b = pos2();
		if (a == null || b == null) {
			return null;
		}
		return new AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
				Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
	}

	private String describeSize() {
		AABB box = selection();
		if (box == null) {
			return "";
		}
		long x = Math.round(box.getXsize());
		long y = Math.round(box.getYsize());
		long z = Math.round(box.getZsize());
		return x + " × " + y + " × " + z + " (" + x * y * z + " blocks)";
	}

	public void start() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}
		AABB box = selection();
		if (box == null) {
			ToggleNotifications.info("Excavator: set both corners first (Set Pos 1 and Set Pos 2, or /excavate pos1 and pos2).");
			return;
		}
		if (box.getXsize() > MAX_SPAN || box.getZsize() > MAX_SPAN
				|| (long) box.getXsize() * (long) box.getYsize() * (long) box.getZsize() > MAX_VOLUME) {
			ToggleNotifications.info("Excavator: the selection is too big (at most " + MAX_SPAN + " blocks across and " + MAX_VOLUME + " blocks).");
			return;
		}
		if (!isEnabled()) {
			setEnabled(true);
		}
		this.skipped.clear();
		this.walkFails.clear();
		this.layerBlocks = List.of();
		this.rescanIn = 0;
		this.running = true;
		ToggleNotifications.info("Excavator: digging out " + describeSize() + ".");
	}

	public void stop(String reason) {
		if (this.running) {
			ToggleNotifications.info("Excavator: " + reason + ".");
		}
		stopQuietly();
	}

	private void stopQuietly() {
		Minecraft mc = Minecraft.getInstance();
		this.running = false;
		release(mc);
		this.aim.release();
		this.aiming = false;
		this.mining = null;
		stopWalking();
		this.keys = Input.EMPTY;
		this.approaching = false;
		this.layerBlocks = List.of();
	}

	private void stopWalking() {
		if (this.walkIssued) {
			ModuleManager.get(AutoMove.class).releaseExternal();
		}
		this.walkIssued = false;
		this.walkGoal = null;
	}

	public Input input(Input current) {
		if (!isRunning() || this.keys == Input.EMPTY || ModuleManager.get(AutoMove.class).isDriving()) {
			return current;
		}
		return this.keys;
	}

	public void tick(Minecraft mc) {
		this.aiming = false;
		this.keys = Input.EMPTY;
		if (!isRunning()) {
			return;
		}
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || mc.gameMode == null) {
			stopQuietly();
			return;
		}
		AABB box = selection();
		if (box == null) {
			stop("the selection was cleared");
			return;
		}
		if (player.getHealth() <= this.stopBelowHealth.get()) {
			stop("stopped, health is low");
			return;
		}
		if (FraydScreens.pausesAutomation(mc) || player.isSpectator()) {
			stopWalking();
			release(mc);
			return;
		}
		if (--this.rescanIn <= 0 || this.layerBlocks.isEmpty()) {
			scan(mc, box);
			this.rescanIn = RESCAN_TICKS;
		}
		if (this.layerBlocks.isEmpty()) {
			if (this.unloaded != null) {
				release(mc);
				if (this.walkToBlocks.get()) {
					walkTo(this.unloaded);
				}
				return;
			}
			stop("finished digging out the selection");
			return;
		}
		Vec3 eyes = player.getEyePosition();
		BlockPos feet = BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ());
		List<BlockPos> sorted = new ArrayList<>(this.layerBlocks);
		sorted.removeIf(pos -> !minable(mc, pos));
		if (sorted.isEmpty()) {
			this.rescanIn = 0;
			release(mc);
			return;
		}
		sorted.sort(Comparator.comparingDouble(pos -> eyes.distanceTo(Vec3.atCenterOf(pos)) + (pos.equals(feet) ? UNDER_FEET_PENALTY : 0.0)));
		double reach = player.blockInteractionRange() - 0.2;
		boolean mined = false;
		for (int i = 0; i < Math.min(CHECKED_CANDIDATES, sorted.size()); i++) {
			BlockPos pos = sorted.get(i);
			Vec3 point = visiblePoint(mc, player, pos, reach);
			if (point != null) {
				stopWalking();
				mine(mc, player, pos, point);
				mined = true;
				break;
			}
		}
		if (!mined) {
			release(mc);
			this.mining = null;
		}
		if (this.walkToBlocks.get()) {
			approach(mc, player, sorted.get(0), mined);
		}
	}

	private void approach(Minecraft mc, LocalPlayer player, BlockPos target, boolean mined) {
		Vec3 center = Vec3.atCenterOf(target);
		double dx = center.x - player.getX();
		double dz = center.z - player.getZ();
		double distance = Math.sqrt(dx * dx + dz * dz);
		if (this.approaching && distance < APPROACH_STOP) {
			this.approaching = false;
		} else if (!this.approaching && (distance > APPROACH_START || !mined)) {
			this.approaching = true;
		}
		if (!this.approaching) {
			stopWalking();
			return;
		}
		if (distance <= LOCAL_WALK && clearWalk(mc, player, center, distance)) {
			stopWalking();
			PathWalker.Control control = PathWalker.keys(player, new Vec3(dx, 0.0, dz), false);
			boolean jump = player.onGround() && player.horizontalCollision;
			this.keys = new Input(control.forward(), control.back(), control.left(), control.right(), jump, false, false);
			if (!mined) {
				this.aiming = true;
				this.aim.look(player, center, false);
			}
			return;
		}
		if (!mined) {
			walkTo(standSpot(mc, player, target));
		}
	}

	private static boolean clearWalk(Minecraft mc, LocalPlayer player, Vec3 target, double distance) {
		double stop = Math.max(0.0, distance - 1.2);
		Vec3 from = player.position();
		Vec3 step = new Vec3(target.x - from.x, 0.0, target.z - from.z).normalize().scale(0.5);
		int feetY = player.getBlockY();
		for (double travelled = 0.5; travelled <= stop; travelled += 0.5) {
			Vec3 at = from.add(step.scale(travelled / 0.5));
			BlockPos feet = BlockPos.containing(at.x, feetY, at.z);
			boolean blocked = !standable(mc, feet);
			if (blocked) {
				if (!standable(mc, feet.above()) || hasCollision(mc, feet.above(3))) {
					return false;
				}
				feetY++;
				continue;
			}
			int drop = 0;
			while (drop <= MAX_DROP && !hasCollision(mc, BlockPos.containing(at.x, feetY - 1 - drop, at.z))) {
				if (!mc.level.getFluidState(BlockPos.containing(at.x, feetY - 1 - drop, at.z)).isEmpty()) {
					return false;
				}
				drop++;
			}
			if (drop > MAX_DROP) {
				return false;
			}
			feetY -= drop;
		}
		return true;
	}

	private static boolean standable(Minecraft mc, BlockPos feet) {
		return !hasCollision(mc, feet) && !hasCollision(mc, feet.above()) && mc.level.getFluidState(feet).isEmpty();
	}

	private static boolean hasCollision(Minecraft mc, BlockPos pos) {
		return !mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty();
	}

	private static BlockPos standSpot(Minecraft mc, LocalPlayer player, BlockPos target) {
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (int dy = -1; dy <= 2; dy++) {
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					if (dx == 0 && dz == 0) {
						continue;
					}
					BlockPos feet = target.offset(dx, dy, dz);
					if (!standable(mc, feet) || !hasCollision(mc, feet.below())) {
						continue;
					}
					double distance = player.distanceToSqr(Vec3.atBottomCenterOf(feet));
					if (distance < bestDistance) {
						bestDistance = distance;
						best = feet;
					}
				}
			}
		}
		return best != null ? best : target;
	}

	private void walkTo(BlockPos target) {
		AutoMove autoMove = ModuleManager.get(AutoMove.class);
		if (target.equals(this.walkGoal) && this.walkIssued) {
			if (autoMove.drivingExternal()) {
				return;
			}
			if (!autoMove.externalArrived()) {
				int fails = this.walkFails.merge(target, 1, Integer::sum);
				if (fails >= WALK_ATTEMPTS) {
					this.skipped.add(target);
					this.walkIssued = false;
					this.walkGoal = null;
					this.rescanIn = 0;
					return;
				}
			}
		}
		if (this.walkIssued && this.walkGoal != null && autoMove.drivingExternal() && this.walkGoal.distManhattan(target) <= 2) {
			return;
		}
		this.walkGoal = target;
		this.walkIssued = true;
		autoMove.driveTo(target.getX(), target.getY(), target.getZ());
	}

	private void mine(Minecraft mc, LocalPlayer player, BlockPos pos, Vec3 point) {
		if (!pos.equals(this.mining)) {
			release(mc);
			this.mining = pos;
			this.miningSince = System.currentTimeMillis();
		} else if (System.currentTimeMillis() - this.miningSince > GIVE_UP_MILLIS) {
			this.skipped.add(pos);
			release(mc);
			this.mining = null;
			return;
		}
		this.aiming = true;
		this.aim.look(player, point, true);
		selectTool(player, mc.level.getBlockState(pos));
		BlockPos aimed = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
		if (pos.equals(aimed)) {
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

	private void release(Minecraft mc) {
		if (this.holding) {
			mc.options.keyAttack.setDown(false);
			this.holding = false;
			if (mc.screen != null && mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
		}
	}

	private void selectTool(LocalPlayer player, BlockState state) {
		Inventory inventory = player.getInventory();
		int minLeft = this.minDurability.get().intValue();
		int best = inventory.getSelectedSlot();
		float bestSpeed = usable(inventory.getSelectedItem(), minLeft) ? speed(inventory.getSelectedItem(), state) : 0.0F;
		for (int slot = 0; slot < Inventory.SELECTION_SIZE; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!usable(stack, minLeft)) {
				continue;
			}
			float speed = speed(stack, state);
			if (speed > bestSpeed + 0.01F) {
				best = slot;
				bestSpeed = speed;
			}
		}
		Hotbar.select(player, best);
	}

	private static boolean usable(ItemStack stack, int minLeft) {
		return minLeft == 0 || !stack.isDamageableItem() || stack.getMaxDamage() - stack.getDamageValue() > minLeft;
	}

	private static float speed(ItemStack stack, BlockState state) {
		float speed = stack.getDestroySpeed(state);
		if (state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state)) {
			speed /= 3.3F;
		}
		return speed;
	}

	private void scan(Minecraft mc, AABB box) {
		int minX = (int) box.minX;
		int minY = (int) box.minY;
		int minZ = (int) box.minZ;
		int maxX = (int) box.maxX - 1;
		int maxY = Math.min((int) box.maxY - 1, mc.level.getMaxY());
		int bottom = Math.max(minY, mc.level.getMinY());
		LocalPlayer player = mc.player;
		this.unloaded = null;
		double unloadedDistance = Double.MAX_VALUE;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int y = maxY; y >= bottom; y--) {
			List<BlockPos> found = new ArrayList<>();
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= (int) box.maxZ - 1; z++) {
					if (!mc.level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
						double distance = player.distanceToSqr(x + 0.5, y + 0.5, z + 0.5);
						if (distance < unloadedDistance) {
							unloadedDistance = distance;
							this.unloaded = new BlockPos(x, y, z);
						}
						continue;
					}
					cursor.set(x, y, z);
					if (minable(mc, cursor)) {
						found.add(cursor.immutable());
					}
				}
			}
			if (!found.isEmpty()) {
				this.layerBlocks = found;
				return;
			}
		}
		this.layerBlocks = List.of();
	}

	private boolean minable(Minecraft mc, BlockPos pos) {
		BlockState state = mc.level.getBlockState(pos);
		if (state.isAir() || state.getBlock() instanceof LiquidBlock || this.skipped.contains(pos)) {
			return false;
		}
		if (state.getDestroySpeed(mc.level, pos) < 0.0F || this.ignoreBlocks.contains(state.getBlock())) {
			return false;
		}
		if (this.skipBlockEntities.get() && state.hasBlockEntity()) {
			return false;
		}
		if (this.avoidLava.get()) {
			for (Direction direction : Direction.values()) {
				if (mc.level.getFluidState(pos.relative(direction)).is(FluidTags.LAVA)) {
					return false;
				}
			}
		}
		return true;
	}

	private static Vec3 visiblePoint(Minecraft mc, LocalPlayer player, BlockPos pos, double reach) {
		Vec3 eyes = player.getEyePosition();
		Vec3 center = Vec3.atCenterOf(pos);
		Vec3 nearest = new Vec3(clamp(eyes.x, pos.getX() + 0.1, pos.getX() + 0.9), clamp(eyes.y, pos.getY() + 0.1, pos.getY() + 0.9),
				clamp(eyes.z, pos.getZ() + 0.1, pos.getZ() + 0.9));
		for (Vec3 point : new Vec3[] {nearest, center}) {
			if (eyes.distanceTo(point) > reach) {
				continue;
			}
			BlockHitResult hit = mc.level.clip(new ClipContext(eyes, point.add(point.subtract(eyes).normalize().scale(0.2)),
					ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
			if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
				return point;
			}
		}
		return null;
	}

	private static double clamp(double value, double min, double max) {
		return value < min ? min : Math.min(value, max);
	}

	public void applyAim() {
		Minecraft mc = Minecraft.getInstance();
		if (isRunning() && this.aiming && mc.player != null) {
			this.aim.apply(mc, mc.player, 1.5);
		}
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || !this.showSelection.get() || mc.level == null || mc.gameRenderer == null) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		boolean seeThrough = this.throughWalls.get();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.lines(seeThrough));
		VertexConsumer quads = WorldBuffers.get().getBuffer(WorldRenderTypes.quads(seeThrough));
		float width = this.lineWidth.get().floatValue();
		BlockPos a = pos1();
		BlockPos b = pos2();
		AABB box = selection();
		if (box != null) {
			WorldLines.filledBox(quads, pose, camera, box, this.fillColor.get());
			edges(lines, pose, camera, box, width);
		}
		if (a != null) {
			WorldLines.box(lines, pose, camera, new AABB(a).inflate(0.01), this.pos1Color.get(), width);
		}
		if (b != null) {
			WorldLines.box(lines, pose, camera, new AABB(b).inflate(0.01), this.pos2Color.get(), width);
		}
		if (isRunning() && this.mining != null) {
			WorldLines.box(lines, pose, camera, new AABB(this.mining).inflate(0.005), 0xFFFFFFFF, width);
		}
	}

	private void edges(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, AABB box, float width) {
		boolean axes = this.axisColors.get();
		int plain = this.lineColor.get();
		double[] ys = {box.minY, box.maxY};
		double[] zs = {box.minZ, box.maxZ};
		double[] xs = {box.minX, box.maxX};
		for (double y : ys) {
			for (double z : zs) {
				WorldLines.segment(lines, pose, camera, new Vec3(box.minX, y, z), new Vec3(box.maxX, y, z), axes ? AXIS_X : plain, width);
			}
		}
		for (double x : xs) {
			for (double z : zs) {
				WorldLines.segment(lines, pose, camera, new Vec3(x, box.minY, z), new Vec3(x, box.maxY, z), axes ? AXIS_Y : plain, width);
			}
		}
		for (double x : xs) {
			for (double y : ys) {
				WorldLines.segment(lines, pose, camera, new Vec3(x, y, box.minZ), new Vec3(x, y, box.maxZ), axes ? AXIS_Z : plain, width);
			}
		}
	}
}
