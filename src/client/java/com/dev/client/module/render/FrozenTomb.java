package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class FrozenTomb {
	private static final float GROW_SECONDS = 0.5F;
	private static final float CRACK_SECONDS = 1.0F;
	private static final float SHATTER_SECONDS = 2.0F;
	private static final float CHARGE_SECONDS = 0.25F;
	private static final float FADE_START_SECONDS = 4.0F;
	private static final float END_SECONDS = 5.0F;
	private static final float FLASH_SECONDS = 0.25F;
	private static final float WAVE_SECONDS = 0.45F;
	private static final float CRACK_STEP_SECONDS = 0.012F;
	private static final float SHAKE = 0.03F;
	private static final int INNER_SPIKES = 7;
	private static final int OUTER_SPIKES = 9;
	private static final int SIDE_CRYSTALS = 4;
	private static final int FIRST_CRACKS = 5;
	private static final int LATE_CRACKS = 5;
	private static final int SPARKLES = 8;
	private static final int MAIN_SHARDS = 55;
	private static final int GROW_PARTICLES = 16;
	private static final int SHATTER_PARTICLES = 60;
	private static final float MAIN_RADIUS = 0.62F;
	private static final float MAIN_HEADROOM = 0.35F;
	private static final float MAIN_TIP = 0.6F;
	private static final float SINK = 0.15F;
	private static final float FROST_PATCH = 2.1F;
	private static final float FROST_AMOUNT = 0.55F;
	private static final double SHARD_RANGE = 96.0;
	private static final int BODY_TINT = 0xCDE4FF;
	private static final BodyShatter.Launch BODY_LAUNCH = new BodyShatter.Launch(0.06, 0.16, 0.08, 0.17);
	private static final BlockParticleOption ICE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState());

	private final ClientLevel level;
	private final AvatarRenderState state;
	private final Vec3 origin;
	private final Vec3 centre;
	private final float volume;
	private final Random random;
	private final List<IceCrystal> crystals = new ArrayList<>();
	private final IceCrystal main;
	private final List<Crack> cracks = new ArrayList<>();
	private final List<Sparkle> sparkles = new ArrayList<>();
	private final List<FrostShard> ice = new ArrayList<>();
	private final List<FrostShard> body = new ArrayList<>();
	private final Map<String, RenderType> types = new HashMap<>();
	private final Identifier skin;
	private final float phase;
	private float brightness = 1.0F;
	private int age;
	private boolean cracked;
	private boolean shattered;

	FrozenTomb(Minecraft mc, AvatarRenderState frozen, Vec3 origin, float top, float volume, Random random) {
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
		this.centre = origin.add(0.0, top * 0.5, 0.0);
		this.volume = volume;
		this.random = random;
		this.phase = random.nextFloat() * 100.0F;
		Vector3f tilt = new Vector3f((random.nextFloat() - 0.5F) * 0.2F, 1.0F, (random.nextFloat() - 0.5F) * 0.2F);
		this.main = new IceCrystal(new Vector3f(0.0F, -SINK, 0.0F), tilt, MAIN_RADIUS, top + MAIN_HEADROOM + SINK, MAIN_TIP,
				0.05F, 0.35F, random, 0.1F);
		this.crystals.add(this.main);
		ring(INNER_SPIKES, 0.4F, 0.3F, 15.0F, 20.0F, 0.14F, 0.1F, 0.9F, 0.6F);
		ring(OUTER_SPIKES, 0.8F, 0.55F, 35.0F, 25.0F, 0.08F, 0.07F, 0.4F, 0.45F);
		for (int i = 0; i < SIDE_CRYSTALS; i++) {
			int side = (i * IceCrystal.SIDES / SIDE_CRYSTALS + random.nextInt(2)) % IceCrystal.SIDES;
			float height = 0.35F + random.nextFloat() * 0.4F;
			Vector3f base = this.main.surface(side, 0.3F + random.nextFloat() * 0.4F, height);
			Vector3f core = new Vector3f(this.main.base).add(new Vector3f(this.main.axis).mul(height * this.main.length));
			Vector3f out = new Vector3f(base).sub(core);
			out.y = 0.0F;
			if (out.lengthSquared() < 1.0E-6F) {
				out.set(1.0F, 0.0F, 0.0F);
			}
			out.normalize();
			base.sub(new Vector3f(out).mul(0.06F));
			Vector3f axis = new Vector3f(out).mul(0.75F).add(0.0F, 0.65F, 0.0F);
			float radius = 0.08F + random.nextFloat() * 0.05F;
			this.crystals.add(new IceCrystal(base, axis, radius, 0.35F + random.nextFloat() * 0.25F, radius * 2.2F,
					0.25F + random.nextFloat() * 0.05F, 0.18F, random, 0.15F));
		}
		for (int i = 0; i < FIRST_CRACKS + LATE_CRACKS; i++) {
			float born = i < FIRST_CRACKS ? CRACK_SECONDS : CRACK_SECONDS + 0.25F + random.nextFloat() * 0.6F;
			addCrack(random.nextInt(IceCrystal.SIDES), 0.2F + random.nextFloat() * 0.6F, 0.15F + random.nextFloat() * 0.7F,
					8 + random.nextInt(6), born, true);
		}
		for (int i = 0; i < SPARKLES; i++) {
			this.sparkles.add(new Sparkle(this.crystals.get(random.nextInt(this.crystals.size())), random.nextFloat() * Mth.TWO_PI,
					5.0F + random.nextFloat() * 6.0F));
		}
		play(SoundEvents.AMETHYST_CLUSTER_PLACE, 1.5F, 0.7F);
		play(SoundEvents.POWDER_SNOW_PLACE, 1.2F, 0.8F);
		play(SoundEvents.GLASS_PLACE, 1.0F, 0.6F);
		for (int i = 0; i < GROW_PARTICLES; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double distance = 0.3 + random.nextDouble() * 0.9;
			this.level.addParticle(ICE, origin.x + Math.cos(angle) * distance, origin.y + 0.1, origin.z + Math.sin(angle) * distance,
					Math.cos(angle) * 0.2, 0.15 + random.nextDouble() * 0.2, Math.sin(angle) * 0.2);
		}
	}

	private void ring(int count, float distance, float distanceRange, float lean, float leanRange, float radius, float radiusRange,
			float length, float lengthRange) {
		for (int i = 0; i < count; i++) {
			float angle = i * Mth.TWO_PI / count + (this.random.nextFloat() - 0.5F) * 0.5F;
			float out = distance + this.random.nextFloat() * distanceRange;
			float tilt = (lean + this.random.nextFloat() * leanRange) * Mth.DEG_TO_RAD;
			float closeness = 1.0F - (out - distance) / distanceRange;
			Vector3f base = new Vector3f(Mth.cos(angle) * out, -0.1F, Mth.sin(angle) * out);
			Vector3f axis = new Vector3f(Mth.cos(angle) * Mth.sin(tilt), Mth.cos(tilt), Mth.sin(angle) * Mth.sin(tilt));
			float r = radius + this.random.nextFloat() * radiusRange;
			float l = length + this.random.nextFloat() * lengthRange * 0.5F + closeness * lengthRange * 0.5F;
			float start = this.random.nextFloat() * (GROW_SECONDS - 0.25F);
			this.crystals.add(new IceCrystal(base, axis, r, l, r * 2.2F, start, 0.2F + this.random.nextFloat() * 0.05F, this.random, 0.15F));
		}
	}

	private void addCrack(int side, float across, float height, int steps, float born, boolean root) {
		List<float[]> points = new ArrayList<>();
		float angle = this.random.nextFloat() * Mth.TWO_PI;
		float width = this.main.faceWidth();
		float length = this.main.length;
		float[] at = {side, across, height};
		points.add(at.clone());
		for (int i = 0; i < steps; i++) {
			angle += (float) this.random.nextGaussian() * 0.6F;
			float step = 0.07F + this.random.nextFloat() * 0.07F;
			at[1] += Mth.cos(angle) * step / width;
			at[2] += Mth.sin(angle) * step / length;
			while (at[1] > 1.0F) {
				at[1] -= 1.0F;
				at[0] += 1.0F;
			}
			while (at[1] < 0.0F) {
				at[1] += 1.0F;
				at[0] -= 1.0F;
			}
			at[2] = Mth.clamp(at[2], 0.02F, 0.98F);
			points.add(at.clone());
			if (steps > 4 && this.random.nextFloat() < 0.3F) {
				addCrack((int) at[0], at[1], at[2], 3 + this.random.nextInt(3), born + (i + 1) * CRACK_STEP_SECONDS, false);
			}
		}
		this.cracks.add(new Crack(points.toArray(new float[0][]), born, root));
	}

	private void play(SoundEvent sound, float loudness, float pitch) {
		if (this.volume > 0.0F) {
			this.level.playLocalSound(this.centre.x, this.centre.y, this.centre.z, sound, SoundSource.PLAYERS, loudness * this.volume, pitch, false);
		}
	}

	boolean tick(Minecraft mc, ClientLevel current) {
		if (current != this.level) {
			return false;
		}
		float before = this.age / 20.0F;
		this.age++;
		float time = this.age / 20.0F;
		this.brightness = 0.3F + 0.7F * this.level.getMaxLocalRawBrightness(BlockPos.containing(this.centre)) / 15.0F;
		if (!this.cracked && time >= CRACK_SECONDS) {
			this.cracked = true;
			play(SoundEvents.AMETHYST_BLOCK_BREAK, 1.5F, 0.6F);
			play(SoundEvents.GLASS_HIT, 1.2F, 0.7F);
		}
		for (Crack crack : this.cracks) {
			if (crack.root() && crack.born() > CRACK_SECONDS && crack.born() > before && crack.born() <= time) {
				play(SoundEvents.GLASS_HIT, 0.8F, 0.8F + this.random.nextFloat() * 0.3F);
			}
		}
		if (!this.shattered && time >= SHATTER_SECONDS) {
			shatter(mc);
		}
		Vec3 eyes = mc.player == null ? this.origin : mc.player.getEyePosition();
		for (FrostShard shard : this.ice) {
			shard.tick(this.level);
		}
		for (FrostShard shard : this.body) {
			shard.tick(this.level);
		}
		this.ice.removeIf(shard -> shard.tooFar(eyes, SHARD_RANGE));
		this.body.removeIf(shard -> shard.tooFar(eyes, SHARD_RANGE));
		return time < END_SECONDS;
	}

	private void shatter(Minecraft mc) {
		this.shattered = true;
		play(SoundEvents.GLASS_BREAK, 2.0F, 0.6F);
		play(SoundEvents.GLASS_BREAK, 1.5F, 0.9F);
		play(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.5F, 0.8F);
		for (IceCrystal crystal : this.crystals) {
			boolean isMain = crystal == this.main;
			int count = isMain ? MAIN_SHARDS : Math.max(3, Math.round(crystal.length * crystal.radius * 45.0F));
			for (int i = 0; i < count; i++) {
				Vector3f inside = crystal.inside(this.random);
				Vec3 at = this.origin.add(inside.x, inside.y, inside.z);
				float roll = this.random.nextFloat();
				float size = isMain ? 0.07F + roll * roll * 0.23F : 0.05F + roll * 0.1F;
				this.ice.add(FrostShard.ice(at, size, launch(at, 0.12, 0.3, 0.12, 0.28), this.random));
			}
		}
		this.body.addAll(BodyShatter.build(mc, this.state, this.origin, this.centre, this.random, BodyShatter.even(4.0F, 3), false, BODY_LAUNCH));
		for (int i = 0; i < SHATTER_PARTICLES; i++) {
			Vector3f inside = this.main.inside(this.random);
			Vec3 at = this.origin.add(inside.x, inside.y, inside.z);
			Vec3 velocity = launch(at, 0.2, 0.3, 0.05, 0.3);
			this.level.addParticle(ICE, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
		}
	}

	private Vec3 launch(Vec3 at, double outMin, double outRange, double upMin, double upRange) {
		double dx = at.x - this.centre.x;
		double dz = at.z - this.centre.z;
		double length = Math.sqrt(dx * dx + dz * dz);
		double angle = length < 1.0E-3 ? this.random.nextDouble() * Math.PI * 2.0 : Math.atan2(dz, dx);
		double out = outMin + this.random.nextDouble() * outRange;
		return new Vec3(Math.cos(angle) * out + (this.random.nextDouble() - 0.5) * 0.06,
				upMin + this.random.nextDouble() * upRange,
				Math.sin(angle) * out + (this.random.nextDouble() - 0.5) * 0.06);
	}

	private float seconds(float partialTick) {
		return (this.age + partialTick) / 20.0F;
	}

	private float fade(float time) {
		return Mth.clamp((END_SECONDS - time) / (END_SECONDS - FADE_START_SECONDS), 0.0F, 1.0F);
	}

	private float charge(float time) {
		return Mth.clamp((time - (SHATTER_SECONDS - CHARGE_SECONDS)) / CHARGE_SECONDS, 0.0F, 1.0F);
	}

	private Vector3f shake(float time) {
		if (time < CRACK_SECONDS || time >= SHATTER_SECONDS) {
			return new Vector3f();
		}
		float k = (time - CRACK_SECONDS) / (SHATTER_SECONDS - CRACK_SECONDS);
		float amount = SHAKE * (0.15F + 0.85F * k * k);
		return new Vector3f(Mth.sin(time * 97.0F + this.phase), Mth.sin(time * 83.0F + this.phase + 1.0F) * 0.4F,
				Mth.sin(time * 71.0F + this.phase + 2.0F)).mul(amount);
	}

	void submit(Minecraft mc, PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector) {
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float time = seconds(partialTick);
		Vec3 cameraPos = camera.pos;
		if (!this.shattered) {
			Vector3f shake = shake(time);
			poseStack.pushPose();
			poseStack.translate(this.origin.x - cameraPos.x + shake.x, this.origin.y - cameraPos.y + shake.y, this.origin.z - cameraPos.z + shake.z);
			mc.getEntityRenderDispatcher().submit(this.state, camera, 0.0, 0.0, 0.0, poseStack, StatueCollector.wrap(collector, this::renderType));
			poseStack.popPose();
			return;
		}
		float alpha = fade(time);
		if (this.skin == null || this.body.isEmpty() || alpha <= 0.0F) {
			return;
		}
		int color = Math.round(alpha * 255.0F) << 24 | BODY_TINT;
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(this.skin), (pose, consumer) -> {
			for (FrostShard shard : this.body) {
				shard.renderSkin(consumer, pose, cameraPos, partialTick, color);
			}
		});
	}

	void render(MultiBufferSource buffers, Vec3 camera, Quaternionf view, float partialTick) {
		float time = seconds(partialTick);
		GlowFx faces = new GlowFx(buffers.getBuffer(WorldRenderTypes.RAY_HAZE), view);
		GlowFx glow = new GlowFx(buffers.getBuffer(WorldRenderTypes.RAY_GLOW), view);
		Vector3f at = new Vector3f((float) (this.origin.x - camera.x), (float) (this.origin.y - camera.y), (float) (this.origin.z - camera.z));
		Vector3f middle = new Vector3f((float) (this.centre.x - camera.x), (float) (this.centre.y - camera.y), (float) (this.centre.z - camera.z));
		Vector3f floor = new Vector3f(at).add(0.0F, 0.02F, 0.0F);
		Vector3f east = new Vector3f(1.0F, 0.0F, 0.0F);
		Vector3f south = new Vector3f(0.0F, 0.0F, 1.0F);
		float grow = Mth.clamp(time / GROW_SECONDS, 0.0F, 1.0F);
		faces.plane(floor, east, south, FROST_PATCH * (0.3F + 0.7F * grow), this.phase, GlowFx.GLOW,
				GlowFx.argb(0.45F * this.brightness * fade(time), 175, 225, 255));
		if (!this.shattered) {
			drawEncased(faces, glow, at, middle, floor, east, south, time, grow);
			return;
		}
		float flash = 1.0F - Mth.clamp((time - SHATTER_SECONDS) / FLASH_SECONDS, 0.0F, 1.0F);
		if (flash > 0.0F) {
			glow.billboard(middle, 1.8F + 2.0F * (1.0F - flash), 0.0F, GlowFx.GLOW, GlowFx.argb(0.7F * flash, 190, 235, 255));
			glow.billboard(middle, 2.6F * flash + 0.6F, this.phase, GlowFx.FLARE, GlowFx.argb(flash, 235, 250, 255));
		}
		float wave = (time - SHATTER_SECONDS) / WAVE_SECONDS;
		if (wave > 0.0F && wave < 1.0F) {
			float radius = 0.6F + 3.2F * (1.0F - (1.0F - wave) * (1.0F - wave));
			glow.plane(new Vector3f(floor).add(0.0F, 0.01F, 0.0F), east, south, radius, this.phase,
					GlowFx.SOFT_RING, GlowFx.argb((1.0F - wave) * (1.0F - wave) * this.brightness, 190, 235, 255));
		}
		float alpha = fade(time);
		if (alpha <= 0.0F) {
			return;
		}
		for (FrostShard shard : this.ice) {
			shard.renderIce(faces, glow, camera, partialTick, alpha, this.brightness);
		}
	}

	private void drawEncased(GlowFx faces, GlowFx glow, Vector3f at, Vector3f middle, Vector3f floor, Vector3f east, Vector3f south,
			float time, float grow) {
		Vector3f shaken = new Vector3f(at).add(shake(time));
		float charge = charge(time);
		for (IceCrystal crystal : this.crystals) {
			crystal.draw(faces, glow, shaken, time, 1.0F, this.brightness, charge);
		}
		drawCracks(glow, shaken, time, charge);
		if (grow < 1.0F) {
			glow.plane(new Vector3f(floor).add(0.0F, 0.01F, 0.0F), east, south, 0.4F + 2.2F * grow, this.phase,
					GlowFx.SOFT_RING, GlowFx.argb(0.8F * (1.0F - grow) * this.brightness, 170, 225, 255));
		}
		float crackFlash = this.cracked ? 1.0F - Mth.clamp((time - CRACK_SECONDS) / FLASH_SECONDS, 0.0F, 1.0F) : 0.0F;
		float inner = 0.22F * grow + 0.5F * charge + 0.3F * crackFlash;
		glow.billboard(middle, 1.7F + charge, 0.0F, GlowFx.GLOW, GlowFx.argb(Math.min(1.0F, inner) * this.brightness, 150, 210, 255));
		if (crackFlash > 0.0F) {
			glow.billboard(middle, 1.4F + crackFlash, this.phase, GlowFx.FLARE, GlowFx.argb(0.8F * crackFlash, 220, 245, 255));
		}
		if (time >= GROW_SECONDS * 0.8F) {
			for (Sparkle sparkle : this.sparkles) {
				float twinkle = Mth.sin(time * sparkle.speed() + sparkle.phase());
				if (twinkle <= 0.0F) {
					continue;
				}
				float strength = twinkle * twinkle * twinkle * twinkle * twinkle * twinkle;
				Vector3f point = sparkle.crystal().apex(time).add(shaken);
				glow.billboard(point, 0.3F * strength + 0.05F, time * 2.0F + sparkle.phase(), GlowFx.FLARE,
						GlowFx.argb(strength * this.brightness, 235, 250, 255));
			}
		}
	}

	private void drawCracks(GlowFx glow, Vector3f at, float time, float charge) {
		for (Crack crack : this.cracks) {
			float shown = (time - crack.born()) / CRACK_STEP_SECONDS;
			if (shown <= 0.0F) {
				continue;
			}
			float[][] points = crack.points();
			int count = Math.min(points.length - 1, (int) shown);
			for (int i = 0; i < count; i++) {
				Vector3f from = this.main.surface((int) points[i][0], points[i][1], points[i][2]).add(at);
				Vector3f to = this.main.surface((int) points[i + 1][0], points[i + 1][1], points[i + 1][2]).add(at);
				if (from.distanceSquared(to) > 0.09F) {
					continue;
				}
				glow.line(from, to, 0.1F, GlowFx.argb((0.35F + 0.3F * charge) * this.brightness, 160, 220, 255));
				glow.line(from, to, 0.03F, GlowFx.argb(this.brightness, 240, 250, 255));
			}
		}
	}

	private RenderType renderType(RenderType original) {
		if (MidasRender.isArmorGlint(original)) {
			return original;
		}
		Identifier texture = MidasRender.sourceTexture(original);
		if (texture == null) {
			return null;
		}
		return this.types.computeIfAbsent(texture.toString(), key -> MidasRender.renderType(texture, this::shaderData));
	}

	private Matrix4f shaderData() {
		float time = seconds(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
		float frost = FROST_AMOUNT * Mth.clamp(time / GROW_SECONDS, 0.0F, 1.0F);
		return new Matrix4f(
				0.0F, 0.0F, 0.0F, 1.0F,
				-1.0E4F, 0.0F, 0.0F, 1.0F,
				frost, 0.0F, 0.0F, 0.0F,
				0.72F, 0.88F, 1.0F, 1.0F);
	}

	private record Crack(float[][] points, float born, boolean root) {
	}

	private record Sparkle(IceCrystal crystal, float phase, float speed) {
	}
}
