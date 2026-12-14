package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public class SafeWalk extends Module {
	private static final double SPEED_LOOKAHEAD = 3.0;
	private static final double LEAVE_MARGIN = 0.05;
	private static final Vec3[] DIRECTIONS = directions();

	private boolean crouching;

	private final EnumSetting<Mode> mode = register(new EnumSetting<>("Mode", Mode.FULL_STOP));
	private final NumberSetting crouchDistance = register(new NumberSetting("Crouch Distance", 0.5, 0.1, 1.5, 0.05, " blocks"));

	public SafeWalk() {
		super("SafeWalk", Category.MOVEMENT, "Stops you from walking off edges.");
		this.crouchDistance.visibleWhen(() -> this.mode.get() == Mode.CROUCH);
	}

	public boolean stopsAtEdges() {
		return isEnabled() && this.mode.get() == Mode.FULL_STOP && !ModuleManager.get(AutoBridger.class).isEnabled()
				&& !ModuleManager.get(AutoMove.class).isDriving();
	}

	public Input input(Input keys, Vec2 moveVector) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (!isEnabled() || this.mode.get() != Mode.CROUCH || player == null || mc.level == null || !player.onGround()
				|| player.getAbilities().flying || ModuleManager.get(AutoBridger.class).isEnabled() || ModuleManager.get(AutoMove.class).isDriving()) {
			this.crouching = false;
			return keys;
		}
		double area = this.crouchDistance.get();
		double speed = player.getDeltaMovement().horizontalDistance();
		boolean approaching = Ledge.wouldFall(mc, player, Ledge.inputDirection(player, moveVector.x, moveVector.y),
				Math.max(area, speed * SPEED_LOOKAHEAD));
		this.crouching = approaching || nearEdge(mc, player, this.crouching ? area + LEAVE_MARGIN : area);
		if (!this.crouching || keys.shift()) {
			return keys;
		}
		return new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), keys.jump(), true, keys.sprint());
	}

	@Override
	protected void onDisable() {
		this.crouching = false;
	}

	private static boolean nearEdge(Minecraft mc, LocalPlayer player, double distance) {
		for (Vec3 direction : DIRECTIONS) {
			if (Ledge.wouldFall(mc, player, direction, distance)) {
				return true;
			}
		}
		return false;
	}

	private static Vec3[] directions() {
		Vec3[] directions = new Vec3[8];
		for (int i = 0; i < 8; i++) {
			double angle = Math.PI / 4.0 * i;
			directions[i] = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
		}
		return directions;
	}

	public enum Mode {
		FULL_STOP("Full Stop"),
		CROUCH("Crouch");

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
