package com.dev.client.module.render;

import com.dev.client.hook.Access;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.module.render.TrajectoryPath.Physics;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class Trajectories extends Module {
	private static final double MARKER_SIZE = 0.15;
	private static final float BOW_SPEED = 3.0F;
	private static final float CROSSBOW_SPEED = 3.15F;
	private static final float TRIDENT_SPEED = 2.5F;
	private static final float THROWABLE_SPEED = 1.5F;
	private static final float POTION_SPEED = 0.5F;
	private static final float POTION_PITCH_OFFSET = -20.0F;
	private static final float WIND_CHARGE_SPEED = 1.5F;
	private static final float MULTISHOT_SPREAD = 10.0F;

	private final BooleanSetting bow = register(new BooleanSetting("Bow", true));
	private final BooleanSetting crossbow = register(new BooleanSetting("Crossbow", true));
	private final BooleanSetting enderPearl = register(new BooleanSetting("Ender Pearl", true));
	private final BooleanSetting potions = register(new BooleanSetting("Thrown Potions", true));
	private final BooleanSetting snowballsEggs = register(new BooleanSetting("Snowballs & Eggs", false));
	private final BooleanSetting trident = register(new BooleanSetting("Trident", true));
	private final BooleanSetting windCharge = register(new BooleanSetting("Wind Charge", true));
	private final ColorSetting yourColor = register(new ColorSetting("Your Color", 0xFFCBA6F7));
	private final ColorSetting othersColor = register(new ColorSetting("Others' Color", 0xFFF38BA8));

	public Trajectories() {
		super("Trajectories", Category.RENDER, "Shows where arrows, pearls and other throwables will land.");
	}

	public void render(Minecraft mc) {
		ClientLevel level = mc.level;
		if (!isEnabled() || level == null || mc.player == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES);

		for (AbstractClientPlayer player : level.players()) {
			if (player.isSpectator()) {
				continue;
			}
			int color = colorFor(mc, player);
			for (TrajectoryPath path : aimedShots(level, player, partialTick)) {
				drawPath(lines, pose, camera, path, color);
			}
		}

		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof Projectile projectile)) {
				continue;
			}
			Physics physics = flightPhysics(projectile);
			if (physics == null) {
				continue;
			}
			Entity owner = projectile.getOwner();
			TrajectoryPath path = TrajectoryPath.simulate(level, projectile.getPosition(partialTick), projectile.getDeltaMovement(),
					physics, e -> e == projectile || e == owner);
			drawPath(lines, pose, camera, path, colorFor(mc, owner));
		}
	}

	private List<TrajectoryPath> aimedShots(ClientLevel level, Player player, float partialTick) {
		List<TrajectoryPath> paths = new ArrayList<>();
		Vec3 origin = player.getPosition(partialTick).add(0.0, player.getEyeHeight() - 0.1, 0.0);
		float pitch = player.getViewXRot(partialTick);
		float yaw = player.getViewYRot(partialTick);

		if (player.isUsingItem()) {
			ItemStack using = player.getUseItem();
			if (using.is(Items.BOW) && this.bow.get()) {
				float power = BowItem.getPowerForTime(player.getTicksUsingItem());
				if (power >= 0.1F) {
					paths.add(fromRotation(level, player, origin, pitch, yaw, 0.0F, power * BOW_SPEED, Physics.ARROW));
				}
			} else if (using.is(Items.TRIDENT) && this.trident.get()) {
				paths.add(fromRotation(level, player, origin, pitch, yaw, 0.0F, TRIDENT_SPEED, Physics.TRIDENT));
			}
			return paths;
		}

		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.is(Items.CROSSBOW)) {
				if (this.crossbow.get() && CrossbowItem.isCharged(stack)) {
					addCrossbowShots(paths, level, player, origin, stack, partialTick);
				}
				return paths;
			}
			if (stack.is(Items.ENDER_PEARL)) {
				if (this.enderPearl.get()) {
					paths.add(fromRotation(level, player, origin, pitch, yaw, 0.0F, THROWABLE_SPEED, Physics.THROWABLE));
				}
				return paths;
			}
			if (stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
				if (this.potions.get()) {
					paths.add(fromRotation(level, player, origin, pitch, yaw, POTION_PITCH_OFFSET, POTION_SPEED, Physics.POTION));
				}
				return paths;
			}
			if (stack.is(Items.WIND_CHARGE)) {
				if (this.windCharge.get()) {
					Vec3 eye = origin.add(0.0, 0.1, 0.0);
					paths.add(fromRotation(level, player, eye, pitch, yaw, 0.0F, WIND_CHARGE_SPEED, Physics.WIND_CHARGE));
				}
				return paths;
			}
			if (stack.is(Items.SNOWBALL) || stack.is(ItemTags.EGGS)) {
				if (this.snowballsEggs.get()) {
					paths.add(fromRotation(level, player, origin, pitch, yaw, 0.0F, THROWABLE_SPEED, Physics.THROWABLE));
				}
				return paths;
			}
		}
		return paths;
	}

	private static TrajectoryPath fromRotation(ClientLevel level, Player player, Vec3 origin, float pitch, float yaw,
			float pitchOffset, float speed, Physics physics) {
		float x = -Mth.sin(yaw * Mth.DEG_TO_RAD) * Mth.cos(pitch * Mth.DEG_TO_RAD);
		float y = -Mth.sin((pitch + pitchOffset) * Mth.DEG_TO_RAD);
		float z = Mth.cos(yaw * Mth.DEG_TO_RAD) * Mth.cos(pitch * Mth.DEG_TO_RAD);
		Vec3 velocity = new Vec3(x, y, z).normalize().scale(speed);
		Vec3 movement = player.getKnownMovement();
		velocity = velocity.add(movement.x, player.onGround() ? 0.0 : movement.y, movement.z);
		return TrajectoryPath.simulate(level, origin, velocity, physics, e -> e == player);
	}

	private static void addCrossbowShots(List<TrajectoryPath> paths, ClientLevel level, Player player, Vec3 origin,
			ItemStack stack, float partialTick) {
		ChargedProjectiles charged = stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
		if (charged.contains(Items.FIREWORK_ROCKET)) {
			return;
		}
		int count = Math.max(1, charged.getItems().size());
		float step = count == 1 ? 0.0F : 2.0F * MULTISHOT_SPREAD / (count - 1);
		float start = ((count - 1) % 2) * step / 2.0F;
		Vec3 view = player.getViewVector(partialTick);
		Vec3 up = player.getUpVector(partialTick);
		float side = 1.0F;
		for (int i = 0; i < count; i++) {
			float angle = start + side * ((i + 1) / 2) * step;
			side = -side;
			Quaternionf rotation = new Quaternionf().setAngleAxis(angle * Mth.DEG_TO_RAD, up.x, up.y, up.z);
			Vector3f direction = view.toVector3f().rotate(rotation);
			Vec3 velocity = new Vec3(direction.x(), direction.y(), direction.z()).normalize().scale(CROSSBOW_SPEED);
			paths.add(TrajectoryPath.simulate(level, origin, velocity, Physics.ARROW, e -> e == player));
		}
	}

	private Physics flightPhysics(Projectile projectile) {
		if (projectile instanceof ThrownTrident thrown) {
			boolean active = !thrown.isNoPhysics() && !Access.isInGround(thrown);
			return this.trident.get() && active ? Physics.TRIDENT : null;
		}
		if (projectile instanceof AbstractArrow arrow) {
			boolean active = !Access.isInGround(arrow);
			return (this.bow.get() || this.crossbow.get()) && active ? Physics.ARROW : null;
		}
		if (projectile instanceof ThrownEnderpearl) {
			return this.enderPearl.get() ? Physics.THROWABLE : null;
		}
		if (projectile instanceof AbstractThrownPotion) {
			return this.potions.get() ? Physics.POTION : null;
		}
		if (projectile instanceof AbstractWindCharge) {
			return this.windCharge.get() ? Physics.WIND_CHARGE : null;
		}
		if (projectile instanceof Snowball || projectile instanceof ThrownEgg) {
			return this.snowballsEggs.get() ? Physics.THROWABLE : null;
		}
		return null;
	}

	private int colorFor(Minecraft mc, Entity owner) {
		return owner == mc.player ? this.yourColor.get() : this.othersColor.get();
	}

	private static void drawPath(VertexConsumer lines, PoseStack.Pose pose, Vec3 camera, TrajectoryPath path, int color) {
		List<Vec3> points = path.points();
		for (int i = 0; i + 1 < points.size(); i++) {
			WorldLines.line(lines, pose, camera, points.get(i), points.get(i + 1), color);
		}
		if (path.hitEntity() != null) {
			WorldLines.box(lines, pose, camera, path.hitEntity().getBoundingBox(), color);
		} else if (path.landed()) {
			WorldLines.box(lines, pose, camera, AABB.ofSize(points.getLast(), MARKER_SIZE * 2, MARKER_SIZE * 2, MARKER_SIZE * 2), color);
		}
	}
}
