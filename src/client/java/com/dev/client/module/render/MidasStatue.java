package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.hook.Access;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

final class MidasStatue {
	private static final SoundEvent KILL_SOUND = SoundEvent.createVariableRangeEvent(Frayd.id("kill_effect.golden_kill"));
	private static final SoundEvent FILL_SOUND = SoundEvent.createVariableRangeEvent(Frayd.id("kill_effect.golden_filling"));
	private static final int HOLD_TICKS = 200;
	private static final double ZONE_HALF = 19.0;
	private static final int FORCED_FILL_TICKS = 10;
	private static final int FADE_DELAY = 10;
	private static final int FADE_TICKS = 20;
	private static final double GRAVITY = 0.08;
	private static final double DRAG = 0.98;
	private static final float TIP_START = 1.5F;
	private static final float TIP_ACCELERATION = 1.6F;
	private static final float HALF_WIDTH = 0.3F;
	private static final float FILL_BELOW = 0.02F;
	private static final float MODEL_UNIT = 1.0F / 16.0F;
	private static final float MODEL_OFFSET = -1.501F;
	private static final long LOOP_MILLIS = 2000L;
	private static final float WINDOW_HALF = 0.25F;
	private static final float PAN_RADIUS = 0.2F;
	private static final float WAVE_MARGIN = 0.12F;
	private static final int SETTLE_TICKS = 15;

	private final ClientLevel level;
	private final EntityRenderState state;
	private final float height;
	private final float bottom;
	private final float top;
	private final float volume;
	private final double x;
	private final double z;
	private final float fallX;
	private final float fallZ;
	private final int fillTicks;
	private final long startMillis = System.currentTimeMillis();
	private final Map<String, RenderType> types = new HashMap<>();
	private final SimpleSoundInstance fillSound;
	private double y;
	private double lastY;
	private double fallSpeed;
	private float angle;
	private float lastAngle;
	private float spin;
	private int age;
	private int dropAge;
	private boolean dropping;
	private boolean landed;
	private boolean toppled;
	private boolean finished;
	private int settledAge;
	private int finishedAge = -1;

	MidasStatue(Minecraft mc, AbstractClientPlayer player, EntityRenderState frozen, int fillTicks, float volume) {
		this.level = (ClientLevel) player.level();
		this.state = frozen != null ? frozen
				: mc.getEntityRenderDispatcher().extractEntity(player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		this.state.nameTag = null;
		this.state.shadowRadius = 0.0F;
		this.state.shadowPieces.clear();
		this.state.displayFireAnimation = false;
		if (this.state instanceof LivingEntityRenderState living) {
			living.hasRedOverlay = false;
			living.deathTime = 0.0F;
		}
		this.x = this.state.x;
		this.y = this.lastY = this.state.y;
		this.z = this.state.z;
		this.height = player.getBbHeight();
		this.fillTicks = Math.max(1, fillTicks);
		this.volume = volume;
		float[] span = modelSpan(mc, this.state);
		this.bottom = span == null ? 0.0F : span[0];
		this.top = span == null ? this.height + 0.1F : span[1];
		double awayX = this.x - (mc.player == null ? this.x : mc.player.getX());
		double awayZ = this.z - (mc.player == null ? this.z + 1.0 : mc.player.getZ());
		double length = Math.sqrt(awayX * awayX + awayZ * awayZ);
		if (length < 1.0E-3) {
			float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
			awayX = Mth.sin(yaw);
			awayZ = -Mth.cos(yaw);
			length = 1.0;
		}
		this.fallX = (float) (awayX / length);
		this.fallZ = (float) (awayZ / length);
		if (volume > 0.0F) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(KILL_SOUND, 1.0F, volume));
			this.fillSound = SimpleSoundInstance.forUI(FILL_SOUND, 1.0F, volume);
			mc.getSoundManager().play(this.fillSound);
		} else {
			this.fillSound = null;
		}
	}

	boolean tick(Minecraft mc, ClientLevel current, LocalPlayer player) {
		if (current != this.level || player == null) {
			stopSound(mc);
			return false;
		}
		this.age++;
		this.lastY = this.y;
		this.lastAngle = this.angle;
		if (!this.dropping && (this.age >= HOLD_TICKS || Math.abs(player.getX() - this.x) > ZONE_HALF || Math.abs(player.getZ() - this.z) > ZONE_HALF)) {
			this.dropping = true;
			this.spin = TIP_START;
			stopSound(mc);
		}
		if (!this.finished && fillProgress(0.0F) >= 1.0F) {
			this.finished = true;
			this.finishedAge = this.age;
			stopSound(mc);
			if (this.volume > 0.0F) {
				mc.getSoundManager().play(SimpleSoundInstance.forUI(KILL_SOUND, 1.0F, this.volume));
			}
		}
		if (!this.dropping) {
			return true;
		}
		this.dropAge++;
		fall();
		tip();
		if (this.landed && this.toppled) {
			this.settledAge++;
		}
		return this.settledAge < FADE_DELAY + FADE_TICKS;
	}

	private void fall() {
		if (this.landed) {
			return;
		}
		this.fallSpeed = (this.fallSpeed - GRAVITY) * DRAG;
		AABB feet = new AABB(this.x - HALF_WIDTH, this.y, this.z - HALF_WIDTH, this.x + HALF_WIDTH, this.y + 0.1, this.z + HALF_WIDTH);
		if (this.level.noCollision(feet.move(0.0, this.fallSpeed, 0.0))) {
			this.y += this.fallSpeed;
			return;
		}
		double low = 0.0;
		double high = this.fallSpeed;
		for (int i = 0; i < 10; i++) {
			double mid = (low + high) / 2.0;
			if (this.level.noCollision(feet.move(0.0, mid, 0.0))) {
				low = mid;
			} else {
				high = mid;
			}
		}
		this.y += low;
		this.fallSpeed = 0.0;
		this.landed = true;
	}

	private void tip() {
		if (this.toppled) {
			return;
		}
		this.spin += TIP_ACCELERATION * Mth.sin(this.angle * Mth.DEG_TO_RAD) + 0.2F;
		this.angle += this.spin;
		if (this.angle >= 90.0F) {
			this.angle = 90.0F;
			if (this.spin > 4.0F) {
				this.spin = -this.spin * 0.25F;
			} else {
				this.spin = 0.0F;
				this.toppled = true;
			}
		}
	}

	void stopSound(Minecraft mc) {
		if (this.fillSound != null) {
			mc.getSoundManager().stop(this.fillSound);
		}
	}

	void submit(Minecraft mc, PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector) {
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 cameraPos = camera.pos;
		double py = Mth.lerp(partialTick, this.lastY, this.y);
		poseStack.pushPose();
		poseStack.translate(this.x - cameraPos.x, py - cameraPos.y, this.z - cameraPos.z);
		poseStack.translate(this.fallX * HALF_WIDTH, 0.0F, this.fallZ * HALF_WIDTH);
		poseStack.mulPose(new Quaternionf().rotationAxis(angle(partialTick) * Mth.DEG_TO_RAD, this.fallZ, 0.0F, -this.fallX));
		poseStack.translate(-this.fallX * HALF_WIDTH, 0.0F, -this.fallZ * HALF_WIDTH);
		mc.getEntityRenderDispatcher().submit(this.state, camera, 0.0, 0.0, 0.0, poseStack, StatueCollector.wrap(collector, this::renderType));
		poseStack.popPose();
	}

	private float angle(float partialTick) {
		return Mth.lerp(partialTick, this.lastAngle, this.angle);
	}

	private RenderType renderType(RenderType original) {
		if (MidasRender.isArmorGlint(original)) {
			return this.settledAge > FADE_DELAY ? null : original;
		}
		Identifier texture = MidasRender.sourceTexture(original);
		if (texture == null) {
			return null;
		}
		boolean gold = !MidasRender.isArmor(original, texture);
		return this.types.computeIfAbsent(gold ? texture.toString() : texture + "|armor",
				key -> MidasRender.renderType(texture, () -> shaderData(gold)));
	}

	private Matrix4f shaderData(boolean gold) {
		Minecraft mc = Minecraft.getInstance();
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		double py = Mth.lerp(partialTick, this.lastY, this.y);
		Vector3f center = new Vector3f(-this.fallX * HALF_WIDTH, (this.bottom + this.top) / 2.0F, -this.fallZ * HALF_WIDTH);
		new Quaternionf().rotationAxis(angle(partialTick) * Mth.DEG_TO_RAD, this.fallZ, 0.0F, -this.fallX).transform(center);
		float cx = (float) (this.x - camera.x) + this.fallX * HALF_WIDTH + center.x;
		float cy = (float) (py - camera.y) + center.y;
		float cz = (float) (this.z - camera.z) + this.fallZ * HALF_WIDTH + center.z;
		float fill = fillProgress(partialTick);
		float fillY = !gold ? -1.0E4F : this.finished || fill >= 1.0F ? 1.0E4F
				: (float) (py - camera.y) + this.bottom - FILL_BELOW - WAVE_MARGIN
						+ (this.top - this.bottom + FILL_BELOW + 2.0F * WAVE_MARGIN) * ease(fill);
		long millis = System.currentTimeMillis() - this.startMillis;
		float[] offset = offset(millis);
		return new Matrix4f(
				cx, cy, cz, (this.top - this.bottom) / 2.0F,
				fillY, offset[0], offset[1], alpha(partialTick),
				0.0F, (millis % 600_000L) / 1000.0F, flow(partialTick), 0.0F,
				0.0F, 0.0F, 0.0F, 0.0F);
	}

	private float fillProgress(float partialTick) {
		float fill = Math.min(1.0F, (this.age + partialTick) / this.fillTicks);
		if (this.dropping) {
			fill = Math.max(fill, Math.min(1.0F, (this.dropAge + partialTick) / FORCED_FILL_TICKS));
		}
		return fill;
	}

	private static float ease(float fill) {
		return 1.0F - (1.0F - fill) * (1.0F - fill);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static float[] modelSpan(Minecraft mc, EntityRenderState state) {
		if (!(state instanceof LivingEntityRenderState living)
				|| !(mc.getEntityRenderDispatcher().getRenderer(state) instanceof LivingEntityRenderer renderer)) {
			return null;
		}
		try {
			EntityModel model = renderer.getModel();
			model.setupAnim(living);
			PoseStack poseStack = new PoseStack();
			Vec3 offset = renderer.getRenderOffset(living);
			poseStack.translate(offset.x, offset.y, offset.z);
			poseStack.scale(living.scale, living.scale, living.scale);
			Access.setupRotations(renderer, living, poseStack, living.bodyRot, living.scale);
			poseStack.scale(-1.0F, -1.0F, 1.0F);
			Access.rendererScale(renderer, living, poseStack);
			poseStack.translate(0.0F, MODEL_OFFSET, 0.0F);
			float[] span = {Float.MAX_VALUE, -Float.MAX_VALUE};
			Vector3f corner = new Vector3f();
			model.root().visit(poseStack, (pose, path, index, cube) -> {
				for (int i = 0; i < 8; i++) {
					pose.pose().transformPosition(
							((i & 1) == 0 ? cube.minX : cube.maxX) * MODEL_UNIT,
							((i & 2) == 0 ? cube.minY : cube.maxY) * MODEL_UNIT,
							((i & 4) == 0 ? cube.minZ : cube.maxZ) * MODEL_UNIT, corner);
					span[0] = Math.min(span[0], corner.y);
					span[1] = Math.max(span[1], corner.y);
				}
			});
			return span[1] > span[0] ? span : null;
		} catch (RuntimeException e) {
			return null;
		}
	}

	private float alpha(float partialTick) {
		float faded = this.settledAge > 0 ? this.settledAge + partialTick - FADE_DELAY : 0.0F;
		return Mth.clamp(1.0F - faded / FADE_TICKS, 0.0F, 1.0F);
	}

	private float flow(float partialTick) {
		if (this.finishedAge < 0) {
			return 1.0F;
		}
		return Mth.clamp(1.0F - (this.age + partialTick - this.finishedAge) / SETTLE_TICKS, 0.0F, 1.0F);
	}

	private static float[] offset(long millis) {
		float angle = (millis % LOOP_MILLIS) / (float) LOOP_MILLIS * Mth.TWO_PI;
		return new float[]{0.5F - WINDOW_HALF - PAN_RADIUS * Mth.cos(angle), 0.5F - WINDOW_HALF + PAN_RADIUS * Mth.sin(angle)};
	}
}
