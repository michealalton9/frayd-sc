package com.dev.client.module.movement;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public class Flight extends Module {
	private static final double HORIZONTAL_DRAG = 0.91;
	private static final double VERTICAL_DRAG = 0.6;
	private static final double SPEED_SCALE = 1.0 / (1.0 - HORIZONTAL_DRAG);
	private static final double VERTICAL_SLOWER = 0.75;
	private static final double GRAVITY = 0.08;
	private static final double AIR_DRAG = 0.98;
	private static final double FLOAT_LIMIT = 0.03125;
	private static final int RISE_TICKS = 3;
	private static final double PACKET_DROP = 0.0313;
	private static final long PACKET_INTERVAL = 1000L;

	public enum Mode {
		GAMEMODE,
		VELOCITY;

		@Override
		public String toString() {
			return this == GAMEMODE ? "Gamemode" : "Velocity";
		}
	}

	public enum AntiKick {
		DROP,
		PACKET,
		NONE;

		@Override
		public String toString() {
			return switch (this) {
				case DROP -> "Drop";
				case PACKET -> "Packet";
				case NONE -> "None";
			};
		}
	}

	private final HeaderSetting general = register(new HeaderSetting("General"));
	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.GAMEMODE));
	private final NumberSetting speed = register(new NumberSetting("Speed", 0.1, 0.0, 1.0, 0.005, ""));
	private final BooleanSetting verticalMatch = register(new BooleanSetting("Vertical Speed Match", false));
	private final HeaderSetting antiKickHeader = register(new HeaderSetting("Anti Kick"));
	private final EnumSetting<AntiKick> antiKick = register(new EnumSetting<>("Anti Kick Mode", AntiKick.DROP));
	private final NumberSetting delay = register(new NumberSetting("Delay", 20, 1, 100, 1, " ticks"));
	private final NumberSetting offTime = register(new NumberSetting("Off Time", 1, 1, 20, 1, " ticks"));
	private final BooleanSetting riseBack = register(new BooleanSetting("Rise Back", true));

	private boolean flying;
	private double motionX;
	private double motionY;
	private double motionZ;
	private int airTicks;
	private int dropLeft;
	private double fallSpeed;
	private double lost;
	private int riseLeft;
	private double riseStep;
	private double lastTickY = Double.NaN;
	private double lastPacketY = Double.MAX_VALUE;
	private long lastPacketDrop;

	public Flight() {
		super("Flight", Category.MOVEMENT, "Lets you fly, either with creative's smooth flight or at full speed instantly.");
		this.speed.displayAs(value -> String.format("%.3f", value));
		this.delay.visibleWhen(() -> this.antiKick.get() == AntiKick.DROP);
		this.offTime.visibleWhen(() -> this.antiKick.get() == AntiKick.DROP);
		this.riseBack.visibleWhen(() -> this.antiKick.get() == AntiKick.DROP);
	}

	@Override
	protected void onEnable() {
		reset();
	}

	@Override
	protected void onDisable() {
		reset();
	}

	private void reset() {
		this.flying = false;
		this.motionX = 0.0;
		this.motionY = 0.0;
		this.motionZ = 0.0;
		clearDrop();
		this.lastPacketY = Double.MAX_VALUE;
		this.lastPacketDrop = 0L;
	}

	private void clearDrop() {
		this.airTicks = 0;
		this.dropLeft = 0;
		this.fallSpeed = 0.0;
		this.lost = 0.0;
		this.riseLeft = 0;
		this.riseStep = 0.0;
		this.lastTickY = Double.NaN;
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || !canFly(player) || this.antiKick.get() != AntiKick.DROP) {
			clearDrop();
			return;
		}
		double y = player.getY();
		boolean descended = !Double.isNaN(this.lastTickY) && y - this.lastTickY < -FLOAT_LIMIT;
		this.lastTickY = y;
		if (this.dropLeft > 0 || this.riseLeft > 0) {
			return;
		}
		if (player.onGround() || descended) {
			this.airTicks = 0;
			return;
		}
		if (++this.airTicks >= this.delay.get().intValue()) {
			this.airTicks = 0;
			this.dropLeft = this.offTime.get().intValue();
			this.fallSpeed = 0.0;
			this.lost = 0.0;
		}
	}

	public boolean move(LocalPlayer player) {
		if (!isEnabled() || !canFly(player)) {
			this.flying = false;
			return false;
		}
		Input keys = player.input.keyPresses;
		int vertical = (keys.jump() ? 1 : 0) - (keys.shift() ? 1 : 0);
		if (player.onGround() && vertical <= 0 && this.dropLeft == 0 && this.riseLeft == 0) {
			this.flying = false;
			return false;
		}
		Vec3 current = player.getDeltaMovement();
		if (!this.flying) {
			this.flying = true;
			this.motionX = current.x;
			this.motionY = 0.0;
			this.motionZ = current.z;
		} else {
			if (current.x == 0.0) {
				this.motionX = 0.0;
			}
			if (current.z == 0.0) {
				this.motionZ = 0.0;
			}
			if (player.verticalCollision) {
				this.motionY = 0.0;
			}
		}
		double base = this.speed.get() * SPEED_SCALE;
		Speed speedModule = ModuleManager.get(Speed.class);
		double horizontalSpeed = speedModule.isEnabled() ? speedModule.perTick(player) : base * (player.isSprinting() ? 2.0 : 1.0);
		double verticalSpeed = base * (this.verticalMatch.get() ? 1.0 : VERTICAL_SLOWER);
		Vec3 direction = direction(player);
		double moveX;
		double moveZ;
		double moveY;
		if (this.mode.get() == Mode.GAMEMODE) {
			double accel = horizontalSpeed * (1.0 - HORIZONTAL_DRAG);
			this.motionX += direction.x * accel;
			this.motionZ += direction.z * accel;
			moveX = this.motionX;
			moveZ = this.motionZ;
			this.motionX *= HORIZONTAL_DRAG;
			this.motionZ *= HORIZONTAL_DRAG;
			this.motionY += vertical * verticalSpeed * (1.0 - VERTICAL_DRAG);
			moveY = this.motionY;
			this.motionY *= VERTICAL_DRAG;
		} else {
			moveX = direction.x * horizontalSpeed;
			moveZ = direction.z * horizontalSpeed;
			moveY = vertical * verticalSpeed;
			this.motionX = moveX;
			this.motionZ = moveZ;
			this.motionY = 0.0;
		}
		if (this.dropLeft > 0) {
			this.fallSpeed = (this.fallSpeed - GRAVITY) * AIR_DRAG;
			double actual = Math.min(moveY, this.fallSpeed);
			this.lost += moveY - actual;
			moveY = actual;
			if (--this.dropLeft == 0) {
				if (this.riseBack.get() && this.lost > 0.0) {
					this.riseLeft = RISE_TICKS;
					this.riseStep = this.lost / RISE_TICKS;
				}
				this.lost = 0.0;
			}
		} else if (this.riseLeft > 0) {
			moveY += this.riseStep;
			this.riseLeft--;
		}
		player.setDeltaMovement(moveX, moveY, moveZ);
		return true;
	}

	public void onMovePacket(ServerboundMovePlayerPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (!isEnabled() || this.antiKick.get() != AntiKick.PACKET || player == null || mc.level == null || !packet.hasPosition()) {
			return;
		}
		double y = packet.getY(Double.MAX_VALUE);
		long now = System.currentTimeMillis();
		if (now - this.lastPacketDrop > PACKET_INTERVAL && this.lastPacketY != Double.MAX_VALUE
				&& mc.level.getBlockState(player.blockPosition().below()).isAir()) {
			Access.setPacketY(packet, this.lastPacketY - PACKET_DROP);
			this.lastPacketDrop = now;
		} else {
			this.lastPacketY = y;
		}
	}

	private static Vec3 direction(LocalPlayer player) {
		Vec2 input = player.input.getMoveVector();
		double length = Math.sqrt(input.x * input.x + input.y * input.y);
		if (length < 1.0E-4) {
			return Vec3.ZERO;
		}
		double strafe = input.x / length;
		double forward = input.y / length;
		float yaw = player.getYRot() * Mth.DEG_TO_RAD;
		double sin = Mth.sin(yaw);
		double cos = Mth.cos(yaw);
		return new Vec3(strafe * cos - forward * sin, 0.0, forward * cos + strafe * sin);
	}

	private static boolean canFly(LocalPlayer player) {
		return !player.getAbilities().flying && !player.isFallFlying() && !player.isPassenger() && !player.isSpectator();
	}
}
