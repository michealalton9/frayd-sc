package com.dev.client.module.combat;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.Vec3;

public class Velocity extends Module {
	private final BooleanSetting knockback = register(new BooleanSetting("Knockback", true));
	private final NumberSetting knockbackHorizontal = register(new NumberSetting("Knockback Horizontal", 0, 0, 1, 0.01, ""));
	private final NumberSetting knockbackVertical = register(new NumberSetting("Knockback Vertical", 0, 0, 1, 0.01, ""));
	private final BooleanSetting explosions = register(new BooleanSetting("Explosions", true));
	private final NumberSetting explosionsHorizontal = register(new NumberSetting("Explosions Horizontal", 0, 0, 1, 0.01, ""));
	private final NumberSetting explosionsVertical = register(new NumberSetting("Explosions Vertical", 0, 0, 1, 0.01, ""));
	private final BooleanSetting liquids = register(new BooleanSetting("Liquids", true));
	private final NumberSetting liquidsHorizontal = register(new NumberSetting("Liquids Horizontal", 0, 0, 1, 0.01, ""));
	private final NumberSetting liquidsVertical = register(new NumberSetting("Liquids Vertical", 0, 0, 1, 0.01, ""));
	private final BooleanSetting entityPush = register(new BooleanSetting("Entity Push", true));
	private final NumberSetting entityPushAmount = register(new NumberSetting("Entity Push Amount", 0, 0, 1, 0.01, ""));
	private final BooleanSetting blocks = register(new BooleanSetting("Blocks", true));
	private final BooleanSetting sinking = register(new BooleanSetting("Sinking", false));
	private final BooleanSetting fishing = register(new BooleanSetting("Fishing", false));
	private final BooleanSetting shulkerLevitation = register(new BooleanSetting("Ignore Shulker Levitation", true));
	private static final int SHULKER_WINDOW_TICKS = 40;
	private int shulkerHitTicks;

	public Velocity() {
		super("Velocity", Category.COMBAT, "Stops knockback, explosions, water, entities, fishing rods and shulker bullets' levitation from moving you.");
		this.knockbackHorizontal.visibleWhen(this.knockback::get);
		this.knockbackVertical.visibleWhen(this.knockback::get);
		this.explosionsHorizontal.visibleWhen(this.explosions::get);
		this.explosionsVertical.visibleWhen(this.explosions::get);
		this.liquidsHorizontal.visibleWhen(this.liquids::get);
		this.liquidsVertical.visibleWhen(this.liquids::get);
		this.entityPushAmount.visibleWhen(this.entityPush::get);
	}

	public void onDamage(ClientboundDamageEventPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || !this.shulkerLevitation.get() || mc.player == null || mc.level == null || packet.entityId() != mc.player.getId()) {
			return;
		}
		if (packet.getSource(mc.level).getDirectEntity() instanceof ShulkerBullet) {
			this.shulkerHitTicks = SHULKER_WINDOW_TICKS;
		}
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null) {
			this.shulkerHitTicks = 0;
			return;
		}
		if (this.shulkerHitTicks > 0) {
			this.shulkerHitTicks--;
			if (this.shulkerLevitation.get() && player.hasEffect(MobEffects.LEVITATION)) {
				player.removeEffectNoUpdate(MobEffects.LEVITATION);
				this.shulkerHitTicks = 0;
			}
		}
		if (!this.sinking.get()) {
			return;
		}
		if (mc.options.keyJump.isDown() || mc.options.keyShift.isDown()) {
			return;
		}
		Vec3 motion = player.getDeltaMovement();
		if ((player.isInWater() || player.isInLava()) && motion.y < 0.0) {
			player.setDeltaMovement(motion.x, 0.0, motion.z);
		}
	}

	public Vec3 knockback(LocalPlayer player, Vec3 movement) {
		if (!isEnabled() || !this.knockback.get()) {
			return movement;
		}
		return scaleChange(player.getDeltaMovement(), movement, this.knockbackHorizontal.get(), this.knockbackVertical.get());
	}

	public void afterExplosion(LocalPlayer player, ClientboundExplodePacket packet) {
		if (!isEnabled() || !this.explosions.get()) {
			return;
		}
		packet.playerKnockback().ifPresent(push -> player.setDeltaMovement(player.getDeltaMovement().subtract(
				push.x * (1.0 - this.explosionsHorizontal.get()),
				push.y * (1.0 - this.explosionsVertical.get()),
				push.z * (1.0 - this.explosionsHorizontal.get()))));
	}

	public Vec3 fluidPush(LocalPlayer player, Vec3 motion) {
		if (!isEnabled() || !this.liquids.get()) {
			return motion;
		}
		return scaleChange(player.getDeltaMovement(), motion, this.liquidsHorizontal.get(), this.liquidsVertical.get());
	}

	public double entityPush() {
		return isEnabled() && this.entityPush.get() ? this.entityPushAmount.get() : 1.0;
	}

	public boolean stopsBlockPush() {
		return isEnabled() && this.blocks.get();
	}

	public boolean stopsFishing() {
		return isEnabled() && this.fishing.get();
	}

	private static Vec3 scaleChange(Vec3 from, Vec3 to, double horizontal, double vertical) {
		return new Vec3(from.x + (to.x - from.x) * horizontal, from.y + (to.y - from.y) * vertical, from.z + (to.z - from.z) * horizontal);
	}
}
