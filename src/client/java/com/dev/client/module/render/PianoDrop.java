package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class PianoDrop {
	private static final SoundEvent IMPACT_SOUND = SoundEvent.createVariableRangeEvent(Frayd.id("kill_effect.piano_impact"));
	private static final double DROP_HEIGHT = 100.0;
	private static final double AIR_GAP = 2.0;
	private static final float RED = 0.75F;
	private static final int RAGDOLL_TICKS = 200;
	private static final int SHARD_TICKS = 200;
	private static final int FADE_TICKS = 20;
	private static final int EXTRA_FALL_TICKS = 200;
	private static final float SHARD_PIXELS = 5.0F;
	private static final int MAX_SPLITS = 5;
	private static final float UNIT = 1.0F / 16.0F;
	private static final float HALF_WIDTH = 0.3F;

	private final ClientLevel level;
	private final AvatarRenderState state;
	private final Identifier skin;
	private final Vec3 origin;
	private final float top;
	private final boolean airborne;
	private final float volume;
	private final double fallSpeed;
	private final PianoModel model;
	private final Quaternionf yaw;
	private final Ragdoll ragdoll;
	private final Vec3 torso;
	private final Random random;
	private final Map<String, RenderType> types = new HashMap<>();
	private final List<PianoShard> shards = new ArrayList<>();
	private double pianoY;
	private double lastPianoY;
	private int pianoLight;
	private int age;
	private int hitAge = -1;
	private int landAge = -1;
	private boolean sounded;

	PianoDrop(Minecraft mc, AvatarRenderState frozen, Vec3 origin, float top, float volume, double fallSpeed, Random random) {
		this.level = mc.level;
		this.state = frozen;
		this.state.nameTag = null;
		this.state.shadowRadius = 0.0F;
		this.state.shadowPieces.clear();
		this.state.displayFireAnimation = false;
		this.state.hasRedOverlay = false;
		this.state.deathTime = 0.0F;
		this.skin = frozen.skin == null ? null : frozen.skin.body().texturePath();
		this.origin = origin;
		this.top = top;
		this.volume = volume;
		this.fallSpeed = fallSpeed;
		this.random = random;
		this.model = PianoModel.get(mc);
		this.yaw = new Quaternionf().rotationY(random.nextFloat() * Mth.TWO_PI);
		this.ragdoll = Ragdoll.create(mc, frozen, origin);
		this.torso = this.ragdoll != null ? this.ragdoll.torso() : origin.add(0.0, top * 0.6, 0.0);
		this.pianoY = this.lastPianoY = origin.y + DROP_HEIGHT;
		AABB below = new AABB(origin.x - HALF_WIDTH, origin.y - AIR_GAP, origin.z - HALF_WIDTH, origin.x + HALF_WIDTH, origin.y, origin.z + HALF_WIDTH);
		this.airborne = this.level.noCollision(below);
	}

	boolean tick(Minecraft mc, ClientLevel current) {
		if (current != this.level) {
			stop();
			return false;
		}
		this.age++;
		if (this.landAge < 0) {
			fall(mc);
		} else {
			this.landAge++;
		}
		if (this.hitAge >= 0) {
			this.hitAge++;
		}
		if (this.ragdoll != null && this.hitAge >= 0) {
			this.ragdoll.tick(this.level);
			this.state.lightCoords = LevelRenderer.getLightColor(this.level, BlockPos.containing(this.ragdoll.center()));
		}
		Vec3 eyes = mc.player == null ? this.origin : mc.player.getEyePosition();
		for (PianoShard shard : this.shards) {
			shard.tick(this.level);
		}
		this.shards.removeIf(shard -> shard.tooFar(eyes, 96.0));
		boolean alive = victimAlpha(0.0F) > 0.0F || (this.landAge >= 0 && this.landAge < SHARD_TICKS && !this.shards.isEmpty())
				|| (this.landAge < 0 && this.age < DROP_HEIGHT / this.fallSpeed + EXTRA_FALL_TICKS);
		if (!alive) {
			stop();
		}
		return alive;
	}

	private void fall(Minecraft mc) {
		this.lastPianoY = this.pianoY;
		if (this.hitAge < 0) {
			double next = this.pianoY - this.fallSpeed;
			if (next > this.origin.y + this.top) {
				this.pianoY = next;
				return;
			}
			hit(mc);
		}
		Vec3 wanted = new Vec3(0.0, -this.fallSpeed, 0.0);
		Vec3 allowed = Entity.collideBoundingBox(null, wanted, box(this.pianoY), this.level, List.of());
		this.pianoY += allowed.y;
		this.pianoLight = LevelRenderer.getLightColor(this.level, BlockPos.containing(this.origin.x, this.pianoY + 0.5, this.origin.z));
		if (allowed.y > wanted.y + 1.0E-7) {
			land(mc);
		}
	}

	private void hit(Minecraft mc) {
		this.hitAge = 0;
		this.state.showCape = false;
		if (this.ragdoll != null) {
			this.ragdoll.start(this.random);
		}
		if (this.airborne) {
			playImpact(mc);
		}
	}

	private void land(Minecraft mc) {
		this.landAge = 0;
		if (!this.sounded) {
			playImpact(mc);
		}
		if (this.model == null) {
			return;
		}
		float[] offset = {this.model.centerX(), this.model.min[1], this.model.centerZ()};
		Vec3 center = new Vec3(this.origin.x, this.pianoY + this.model.height() / 2.0, this.origin.z);
		for (PianoModel.Element element : this.model.elements) {
			int[] splits = new int[3];
			for (int axis = 0; axis < 3; axis++) {
				splits[axis] = Mth.clamp(Math.round((element.to[axis] - element.from[axis]) / SHARD_PIXELS), 1, MAX_SPLITS);
			}
			Quaternionf rotation = new Quaternionf(this.yaw).mul(element.rotation);
			for (int i = 0; i < splits[0]; i++) {
				for (int j = 0; j < splits[1]; j++) {
					for (int k = 0; k < splits[2]; k++) {
						float[] lo = new float[3];
						float[] hi = new float[3];
						int[] index = {i, j, k};
						for (int axis = 0; axis < 3; axis++) {
							float size = (element.to[axis] - element.from[axis]) / splits[axis];
							lo[axis] = element.from[axis] + size * index[axis];
							hi[axis] = lo[axis] + size;
						}
						Vector3f local = element.place(PianoShard.center(lo, hi)).sub(offset[0], offset[1], offset[2]).mul(UNIT);
						this.yaw.transform(local);
						Vec3 at = new Vec3(this.origin.x + local.x, this.pianoY + local.y, this.origin.z + local.z);
						this.shards.add(new PianoShard(element, lo, hi, at, rotation, launch(at, center), this.random));
					}
				}
			}
		}
	}

	private Vec3 launch(Vec3 at, Vec3 center) {
		double dx = at.x - center.x;
		double dz = at.z - center.z;
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0E-3) {
			double angle = this.random.nextDouble() * Math.PI * 2.0;
			dx = Math.cos(angle);
			dz = Math.sin(angle);
			length = 1.0;
		}
		double out = 0.1 + this.random.nextDouble() * 0.3;
		double up = 0.15 + this.random.nextDouble() * 0.35;
		return new Vec3(dx / length * out + (this.random.nextDouble() - 0.5) * 0.1, up,
				dz / length * out + (this.random.nextDouble() - 0.5) * 0.1);
	}

	private void playImpact(Minecraft mc) {
		this.sounded = true;
		if (this.volume > 0.0F) {
			this.level.playLocalSound(this.origin.x, this.origin.y, this.origin.z, IMPACT_SOUND, SoundSource.PLAYERS, this.volume, 1.0F, false);
		}
	}

	private AABB box(double y) {
		float half = this.model == null ? 0.5F : this.model.halfWidth();
		float height = this.model == null ? 1.0F : this.model.height();
		return new AABB(this.origin.x - half, y, this.origin.z - half, this.origin.x + half, y + height, this.origin.z + half);
	}

	void stop() {
		if (this.ragdoll != null) {
			this.ragdoll.stop();
		}
	}

	void submit(Minecraft mc, PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector) {
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 cameraPos = camera.pos;
		if (victimAlpha(partialTick) > 0.0F) {
			poseStack.pushPose();
			poseStack.translate(this.origin.x - cameraPos.x, this.origin.y - cameraPos.y, this.origin.z - cameraPos.z);
			mc.getEntityRenderDispatcher().submit(this.state, camera, 0.0, 0.0, 0.0, poseStack, StatueCollector.wrap(collector, this::renderType));
			poseStack.popPose();
		}
		if (this.hitAge < 0) {
			StopSign.submit(poseStack, camera, collector, this.torso);
		}
		if (this.model == null) {
			return;
		}
		if (this.landAge < 0) {
			submitPiano(poseStack, cameraPos, partialTick, collector);
		} else if (!this.shards.isEmpty()) {
			int alpha = Math.round(255.0F * Mth.clamp((SHARD_TICKS - this.landAge - partialTick) / FADE_TICKS, 0.0F, 1.0F));
			if (alpha <= 0) {
				return;
			}
			for (int texture = 0; texture < this.model.textures.size(); texture++) {
				int index = texture;
				collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(this.model.textures.get(texture)), (pose, consumer) -> {
					for (PianoShard shard : this.shards) {
						shard.render(consumer, pose, cameraPos, partialTick, alpha, index);
					}
				});
			}
		}
	}

	private void submitPiano(PoseStack poseStack, Vec3 cameraPos, float partialTick, SubmitNodeCollector collector) {
		double y = Mth.lerp(partialTick, this.lastPianoY, this.pianoY);
		float[] offset = {this.model.centerX(), this.model.min[1], this.model.centerZ()};
		int light = this.pianoLight == 0 ? LevelRenderer.getLightColor(this.level, BlockPos.containing(this.origin.x, y, this.origin.z)) : this.pianoLight;
		for (int texture = 0; texture < this.model.textures.size(); texture++) {
			int index = texture;
			collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(this.model.textures.get(texture)), (pose, consumer) -> {
				for (PianoModel.Element element : this.model.elements) {
					Vector3f pivot = new Vector3f(element.origin[0], element.origin[1], element.origin[2]);
					Vector3f at = new Vector3f(pivot).sub(offset[0], offset[1], offset[2]).mul(UNIT);
					this.yaw.transform(at).add((float) (this.origin.x - cameraPos.x), (float) (y - cameraPos.y), (float) (this.origin.z - cameraPos.z));
					Quaternionf rotation = new Quaternionf(this.yaw).mul(element.rotation);
					PianoModel.emit(consumer, pose, element, element.from, element.to, pivot, rotation, at, light, 255, index);
				}
			});
		}
	}

	private RenderType renderType(RenderType original) {
		if (MidasRender.isArmorGlint(original)) {
			return victimAlpha(0.0F) < 1.0F ? null : original;
		}
		Identifier texture = MidasRender.sourceTexture(original);
		if (texture == null) {
			return null;
		}
		boolean isSkin = texture.equals(this.skin);
		return this.types.computeIfAbsent(isSkin ? texture + "|skin" : texture.toString(),
				key -> MidasRender.renderType(texture, () -> shaderData(isSkin)));
	}

	private Matrix4f shaderData(boolean isSkin) {
		float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		return new Matrix4f(
				0.0F, 0.0F, 0.0F, 1.0F,
				-1.0E4F, 0.0F, 0.0F, victimAlpha(partialTick),
				isSkin && this.hitAge < 0 ? RED : 0.0F, 0.0F, 0.0F, 0.0F,
				0.0F, 0.0F, 0.0F, 0.0F);
	}

	private float victimAlpha(float partialTick) {
		if (this.hitAge < 0) {
			return 1.0F;
		}
		return Mth.clamp((RAGDOLL_TICKS + FADE_TICKS - this.hitAge - partialTick) / FADE_TICKS, 0.0F, 1.0F);
	}
}
