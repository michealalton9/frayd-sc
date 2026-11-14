package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class Jesus extends Module {
	private static final double SURFACE_MARGIN = 0.001;
	private static final double BOB_DEPTH = 0.2;
	private static final double BOB_SPEED = 0.1;
	private static final double SURFACE_SPEED = 0.2;
	private static final double MAX_STEP = 1.0;
	private static final double STEP_REACH = 0.5;
	private static final double LAVA_LIFT = 1.0 / 9.0;

	private final BooleanSetting dipIfSneak = register(new BooleanSetting("Dip If Sneak", true));
	private final BooleanSetting powderedSnow = register(new BooleanSetting("Powdered Snow", true));
	private final HeaderSetting waterHeader = register(new HeaderSetting("Water"));
	private final EnumSetting<Mode> waterMode = register(new EnumSetting<>("Water Mode", Mode.SOLID));
	private final BooleanSetting dipIfOnFire = register(new BooleanSetting("Dip If On Fire", true));
	private final HeaderSetting lavaHeader = register(new HeaderSetting("Lava"));
	private final EnumSetting<Mode> lavaMode = register(new EnumSetting<>("Lava Mode", Mode.SOLID));
	private final BooleanSetting dipIfResistant = register(new BooleanSetting("Dip If Resistant", false));

	public Jesus() {
		super("Jesus", Category.MOVEMENT, "Walk on water, lava and powder snow.");
	}

	public VoxelShape liquidShape(VoxelShape original, FluidState fluid, BlockGetter level, BlockPos pos, LocalPlayer player) {
		if (!walks(fluid, player) || modeFor(fluid) != Mode.SOLID) {
			return original;
		}
		float height = fluid.getHeight(level, pos);
		if (player.getY() < pos.getY() + height - SURFACE_MARGIN && !stepsOnto(fluid, level, pos, player)) {
			return original;
		}
		return Shapes.box(0.0, 0.0, 0.0, 1.0, top(fluid, level, pos), 1.0);
	}

	public boolean standsOn(FluidState fluid, Level level, BlockPos pos, LocalPlayer player) {
		return fluid.is(FluidTags.LAVA) && walks(fluid, player) && this.lavaMode.get() == Mode.SOLID
				&& player.getY() >= pos.getY() + fluid.getHeight(level, pos) - SURFACE_MARGIN;
	}

	public float maxUpStep(float original, LocalPlayer player) {
		if (!isEnabled() || !player.onGround() || player.isInWater() || player.isInLava()) {
			return original;
		}
		Level level = player.level();
		AABB box = player.getBoundingBox().inflate(STEP_REACH, 0.0, STEP_REACH);
		double feet = player.getY();
		int y = Mth.floor(feet);
		double step = original;
		for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(box.minX), y, Mth.floor(box.minZ), Mth.floor(box.maxX), y, Mth.floor(box.maxZ))) {
			FluidState fluid = level.getFluidState(pos);
			if (walks(fluid, player) && modeFor(fluid) == Mode.SOLID && stepsOnto(fluid, level, pos, player)) {
				step = Math.max(step, pos.getY() + top(fluid, level, pos) - feet);
			}
		}
		return (float) step;
	}

	public boolean walksOnPowderSnow(LocalPlayer player) {
		return isEnabled() && this.powderedSnow.get() && !(this.dipIfSneak.get() && player.isShiftKeyDown());
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null) {
			return;
		}
		double rise = Math.max(rise(player.isInWater(), this.waterMode.get(), true, FluidTags.WATER, player),
				rise(player.isInLava(), this.lavaMode.get(), false, FluidTags.LAVA, player));
		rise = Math.max(rise, liftOntoLava(player));
		if (rise > 0.0) {
			Vec3 motion = player.getDeltaMovement();
			player.setDeltaMovement(motion.x, Math.max(motion.y, rise), motion.z);
		}
	}

	private double liftOntoLava(LocalPlayer player) {
		if (player.isInLava() || this.lavaMode.get() != Mode.SOLID || !walks(false, player)) {
			return 0.0;
		}
		Level level = player.level();
		double feet = player.getY();
		BlockPos pos = BlockPos.containing(player.getX(), feet, player.getZ());
		FluidState fluid = level.getFluidState(pos);
		if (!fluid.is(FluidTags.LAVA)) {
			return 0.0;
		}
		double surface = pos.getY() + fluid.getHeight(level, pos);
		double top = pos.getY() + top(fluid, level, pos);
		if (feet < surface - SURFACE_MARGIN || feet >= top - SURFACE_MARGIN) {
			return 0.0;
		}
		return top - feet;
	}

	private static double top(FluidState fluid, BlockGetter level, BlockPos pos) {
		return fluid.getHeight(level, pos) + (fluid.is(FluidTags.LAVA) ? LAVA_LIFT : 0.0);
	}

	private double rise(boolean in, Mode mode, boolean water, TagKey<Fluid> tag, LocalPlayer player) {
		if (!in || !walks(water, player)) {
			return 0.0;
		}
		if (mode == Mode.SOLID) {
			return SURFACE_SPEED;
		}
		return player.getFluidHeight(tag) > BOB_DEPTH ? BOB_SPEED : 0.0;
	}

	private boolean stepsOnto(FluidState fluid, BlockGetter level, BlockPos pos, LocalPlayer player) {
		boolean lava = fluid.is(FluidTags.LAVA);
		if (lava ? player.isInLava() : player.isInWater()) {
			return false;
		}
		double feet = player.getY();
		if (feet < pos.getY() - SURFACE_MARGIN || pos.getY() + top(fluid, level, pos) - feet > MAX_STEP) {
			return false;
		}
		return !level.getFluidState(pos.above()).getType().isSame(fluid.getType());
	}

	private Mode modeFor(FluidState fluid) {
		return fluid.is(FluidTags.LAVA) ? this.lavaMode.get() : this.waterMode.get();
	}

	private boolean walks(FluidState fluid, LocalPlayer player) {
		if (fluid.isEmpty()) {
			return false;
		}
		return walks(!fluid.is(FluidTags.LAVA), player);
	}

	private boolean walks(boolean water, LocalPlayer player) {
		if (!isEnabled() || this.dipIfSneak.get() && player.isShiftKeyDown()) {
			return false;
		}
		if (water) {
			return !(this.dipIfOnFire.get() && player.isOnFire());
		}
		return !(this.dipIfResistant.get() && player.hasEffect(MobEffects.FIRE_RESISTANCE));
	}

	public enum Mode {
		SOLID("Solid"),
		BOB("Bob");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
