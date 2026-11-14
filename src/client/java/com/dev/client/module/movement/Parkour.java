package com.dev.client.module.movement;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;

public class Parkour extends Module {
	private static final double STR_MIN = 0.01;
	private static final double STR_MAX = 0.03;

	private final NumberSetting edgeDistance = register(new NumberSetting("Edge Distance", 0.001, 0.001, 0.1, 0.001, ""));
	private final BooleanSetting str = register(new BooleanSetting("STR", true));

	private final Random random = new Random();
	private double extra;

	public Parkour() {
		super("Parkour", Category.MOVEMENT, "Jumps by itself right at the edge of a block.");
		this.edgeDistance.displayAs(blocks -> String.format("%.3f", blocks));
		roll();
	}

	@Override
	protected void onEnable() {
		roll();
	}

	private void roll() {
		this.extra = STR_MIN + this.random.nextDouble() * (STR_MAX - STR_MIN);
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || !player.onGround() || mc.options.keyJump.isDown()
				|| player.isShiftKeyDown() || mc.options.keyShift.isDown()) {
			return;
		}
		double edge = this.edgeDistance.get() + (this.str.get() ? this.extra : 0.0);
		AABB below = player.getBoundingBox().move(0.0, -0.5, 0.0).inflate(-edge, 0.0, -edge);
		if (mc.level.getBlockCollisions(player, below).iterator().hasNext()) {
			return;
		}
		player.jumpFromGround();
		roll();
	}
}
