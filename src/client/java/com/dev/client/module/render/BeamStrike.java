package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class BeamStrike {
	private static final SoundEvent SOUND = SoundEvent.createVariableRangeEvent(Frayd.id("kill_effect.beam"));
	private static final double HEIGHT = 32.0;
	private static final double LEAN = 60.0;
	private static final double MAX_LEAN = 28.0;
	private static final double STILL = 0.03;
	private static final int OPEN_TICKS = 6;
	private static final int RING_OPEN_TICKS = 8;
	private static final int FULL_TICKS = 56;
	private static final int BEAM_TICKS = 76;
	private static final float PULSE_EVERY = 5.0F;
	private static final float PULSE_TRAVEL = 9.0F;
	private static final int MOTES = 44;
	private static final int NODES = 4;
	private static final int FUNNEL_STRANDS = 6;
	private static final float FUNNEL_LENGTH = 5.0F;
	private static final int SPARKS_PER_TICK = 3;
	private static final float SPARK_LIFE = 8.0F;
	private static final float QUAKE_EVERY = 12.0F;
	private static final float QUAKE_TICKS = 10.0F;
	private static final int RAGDOLL_TICKS = 200;
	private static final int FADE_TICKS = 20;
	private static final int ARC_TICKS = 3;
	private static final int WAVE_TICKS = 14;
	private static final float TINT = 0.45F;
	private static final double PUSH = 0.04;
	private static final float WIDTH = 1.6F;
	private static final float RING_RADIUS = 4.2F;
	private static final float OVERSHOOT = 0.25F;
	private static final int SEGMENTS = 24;
	private static final int GROUND_SEARCH = 6;
	private static final int DUST = 0xFF2A1A;

	private final ClientLevel level;
	private final AvatarRenderState state;
	private final Identifier skin;
	private final Vec3 origin;
	private final Vec3 source;
	private final Vec3 fallback;
	private final double ground;
	private final Ragdoll ragdoll;
	private final Random random;
	private final float phase;
	private final int seed;
	private final Map<String, RenderType> types = new HashMap<>();
	private final List<Arc> arcs = new ArrayList<>();
	private int age;

	BeamStrike(Minecraft mc, AvatarRenderState frozen, Vec3 origin, Vec3 motion, float top, float volume, Random random) {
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
		this.random = random;
		this.phase = random.nextFloat() * 100.0F;
		this.seed = random.nextInt();
		this.ragdoll = Ragdoll.create(mc, frozen, origin);
		this.fallback = this.ragdoll != null ? this.ragdoll.torso() : origin.add(0.0, top * 0.6, 0.0);
		this.source = this.fallback.add(lean(motion));
		this.ground = findGround(origin);
		if (this.ragdoll != null) {
			this.state.showCape = false;
			this.ragdoll.launch(motion, this.fallback.subtract(this.source).normalize(), random);
		}
		if (volume > 0.0F) {
			this.level.playLocalSound(origin.x, origin.y + 1.0, origin.z, SOUND, SoundSource.PLAYERS, volume, 1.0F, false);
		}
		burst(this.fallback);
		spawnArcs();
	}

	private static Vec3 lean(Vec3 motion) {
		double speed = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
		if (speed < STILL) {
			return new Vec3(0.0, HEIGHT, 0.0);
		}
		double scale = Math.min(LEAN, MAX_LEAN / speed);
		return new Vec3(-motion.x * scale, HEIGHT, -motion.z * scale);
	}

	private double findGround(Vec3 at) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, at.y + 0.5, at.z).mutable();
		for (int i = 0; i < GROUND_SEARCH; i++) {
			VoxelShape shape = this.level.getBlockState(pos).getCollisionShape(this.level, pos);
			if (!shape.isEmpty()) {
				double top = pos.getY() + shape.max(Direction.Axis.Y);
				if (top <= at.y + 0.5) {
					return top;
				}
			}
			pos.move(Direction.DOWN);
		}
		return Double.NaN;
	}

	boolean tick(Minecraft mc, ClientLevel current) {
		if (current != this.level) {
			stop();
			return false;
		}
		this.age++;
		if (this.ragdoll != null) {
			if (this.age < BEAM_TICKS) {
				Vec3 direction = this.ragdoll.torso().subtract(this.source).normalize();
				this.ragdoll.push(direction.scale(PUSH * width(this.age)));
			}
			this.ragdoll.tick(this.level);
			this.state.lightCoords = LevelRenderer.getLightColor(this.level, BlockPos.containing(this.ragdoll.center()));
		}
		this.arcs.removeIf(arc -> this.age - arc.born() >= ARC_TICKS);
		if (this.age < BEAM_TICKS) {
			if (this.age % 2 == 0) {
				spawnArcs();
			}
			sparks(target(1.0F));
		}
		boolean alive = this.age < BEAM_TICKS || victimAlpha(0.0F) > 0.0F;
		if (!alive) {
			stop();
		}
		return alive;
	}

	void stop() {
		if (this.ragdoll != null) {
			this.ragdoll.stop();
		}
	}

	private Vec3 target(float partialTick) {
		return this.ragdoll != null ? this.ragdoll.torso(partialTick) : this.fallback;
	}

	private static float width(float t) {
		if (t < OPEN_TICKS) {
			return easeOutBack(t / OPEN_TICKS);
		}
		if (t <= FULL_TICKS) {
			return 1.0F;
		}
		float u = Mth.clamp((t - FULL_TICKS) / (BEAM_TICKS - FULL_TICKS), 0.0F, 1.0F);
		return (float) Math.pow(1.0F - u, 1.4);
	}

	private static float brightness(float t) {
		if (t >= BEAM_TICKS) {
			return 0.0F;
		}
		float u = Mth.clamp((t - FULL_TICKS) / (BEAM_TICKS - FULL_TICKS), 0.0F, 1.0F);
		return Math.min(1.0F, t / 2.0F) * (1.0F - u * u * u * u);
	}

	private static float easeOutBack(float x) {
		float c1 = 1.70158F;
		float c3 = c1 + 1.0F;
		float k = Mth.clamp(x, 0.0F, 1.0F) - 1.0F;
		return 1.0F + c3 * k * k * k + c1 * k * k;
	}

	private float next(float from, float to) {
		return from + this.random.nextFloat() * (to - from);
	}

	private float jitter(float amount) {
		return (this.random.nextFloat() - 0.5F) * amount;
	}

	private void spawnArcs() {
		float w = width(this.age);
		if (w < 0.05F) {
			return;
		}
		double length = Math.max(1.0, target(1.0F).distanceTo(this.source));
		for (int arc = 0; arc < 2; arc++) {
			float start = next(0.05F, 0.9F);
			float span = (float) (next(1.5F, 5.0F) / length);
			float angle = next(0.0F, Mth.TWO_PI);
			float drift = jitter(1.2F);
			float reach = this.random.nextFloat() < 0.4F ? next(1.2F, 3.2F) : 0.0F;
			float[][] points = new float[8][];
			for (int i = 0; i < points.length; i++) {
				float t = i / (points.length - 1.0F);
				float f = Math.min(1.0F, start + span * t + (float) (jitter(0.3F) / length));
				float radius = WIDTH * w * 0.45F + reach * t * t + jitter(0.35F) * w;
				float a = angle + drift * t + jitter(0.5F);
				points[i] = new float[]{f, Mth.cos(a) * radius, Mth.sin(a) * radius};
			}
			this.arcs.add(new Arc(points, false, this.age));
		}
		if (this.random.nextFloat() < 0.6F) {
			float ring = RING_RADIUS * ringScale(this.age);
			float angle = next(0.0F, Mth.TWO_PI);
			float[][] points = new float[7][];
			for (int i = 0; i < points.length; i++) {
				float t = i / (points.length - 1.0F);
				float radius = Math.max(WIDTH * w * 0.3F, ring * (1.0F - t) + jitter(0.6F) * (1.0F - t));
				float a = angle + jitter(0.3F) * (1.0F - t);
				points[i] = new float[]{(float) (t * 0.8 / length), Mth.cos(a) * radius, Mth.sin(a) * radius};
			}
			this.arcs.add(new Arc(points, false, this.age));
		}
		if (!Double.isNaN(this.ground)) {
			int count = 1 + this.random.nextInt(2);
			for (int arc = 0; arc < count; arc++) {
				float angle = next(0.0F, Mth.TWO_PI);
				float reach = next(1.5F, 4.0F);
				float[][] points = new float[7][];
				for (int i = 0; i < points.length; i++) {
					float t = i / (points.length - 1.0F);
					float side = i == 0 ? 0.0F : jitter(0.6F);
					float along = reach * t;
					points[i] = new float[]{
							Mth.cos(angle) * along - Mth.sin(angle) * side,
							0.05F + next(0.0F, 0.25F) * t,
							Mth.sin(angle) * along + Mth.cos(angle) * side};
				}
				this.arcs.add(new Arc(points, true, this.age));
			}
		}
	}

	private void burst(Vec3 at) {
		this.level.addParticle(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFF2A1A), at.x, at.y, at.z, 0.0, 0.0, 0.0);
		for (int i = 0; i < 12; i++) {
			this.level.addParticle(ParticleTypes.LAVA, at.x + jitter(0.6F), at.y + jitter(0.6F), at.z + jitter(0.6F), 0.0, 0.0, 0.0);
		}
	}

	private void sparks(Vec3 at) {
		if (width(this.age) < 0.2F) {
			return;
		}
		for (int i = 0; i < 2; i++) {
			this.level.addParticle(new DustParticleOptions(DUST, 1.4F), at.x + jitter(0.8F), at.y + jitter(0.8F), at.z + jitter(0.8F), 0.0, 0.0, 0.0);
		}
		this.level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, jitter(1.2F), next(0.0F, 0.5F), jitter(1.2F));
		if (this.random.nextFloat() < 0.3F) {
			this.level.addParticle(ParticleTypes.LAVA, at.x, at.y, at.z, 0.0, 0.0, 0.0);
		}
		if (!Double.isNaN(this.ground) && Math.abs(at.y - this.ground) < 3.0) {
			this.level.addParticle(ParticleTypes.SMOKE, at.x + jitter(1.2F), this.ground + 0.1, at.z + jitter(1.2F), 0.0, 0.04, 0.0);
		}
	}

	private static float ringScale(float t) {
		return easeOutBack(t / RING_OPEN_TICKS) * (0.55F + 0.45F * width(t));
	}

	void render(MultiBufferSource buffers, Vec3 camera, Quaternionf view, float partialTick) {
		float t = this.age + partialTick;
		float light = brightness(t);
		if (light <= 0.0F) {
			return;
		}
		float w = width(t);
		float flash = (float) Math.exp(-t / 3.0);
		Vec3 target = target(partialTick);
		Vec3 axis = target.subtract(this.source);
		double length = axis.length();
		if (length < 1.0E-3) {
			return;
		}
		Vec3 direction = axis.scale(1.0 / length);
		Vector3f start = relative(this.source, camera);
		Vector3f hit = relative(target, camera);
		Vector3f end = relative(target.add(direction.scale(OVERSHOOT)), camera);
		Vector3f along = new Vector3f((float) direction.x, (float) direction.y, (float) direction.z);
		Vector3f u = new Vector3f(along).cross(Math.abs(along.y) < 0.9F ? 0.0F : 1.0F, Math.abs(along.y) < 0.9F ? 1.0F : 0.0F, 0.0F).normalize();
		Vector3f v = new Vector3f(along).cross(u).normalize();
		GlowFx haze = new GlowFx(buffers.getBuffer(WorldRenderTypes.RAY_HAZE), view);
		GlowFx glow = new GlowFx(buffers.getBuffer(WorldRenderTypes.RAY_GLOW), view);
		GlowFx core = new GlowFx(buffers.getBuffer(WorldRenderTypes.RAY_CORE), view);
		float spanLength = start.distance(end);

		Vector3f[] column = new Vector3f[SEGMENTS + 1];
		float[] widths = new float[SEGMENTS + 1];
		for (int i = 0; i <= SEGMENTS; i++) {
			float f = i / (float) SEGMENTS;
			column[i] = new Vector3f(start).lerp(end, f);
			float pinch = 0.45F + 0.55F * smooth(f / 0.12F);
			float flicker = 1.0F + 0.07F * Mth.sin(t * 1.7F + i * 0.9F + this.phase) + 0.05F * Mth.sin(t * 3.1F - i * 1.7F);
			widths[i] = WIDTH * w * pinch * (1.0F + 0.15F * f) * flicker;
		}
		haze.ribbon(column, widths, 2.8F, null, GlowFx.argb(0.45F * light, 90, 0, 0));
		glow.ribbon(column, widths, 2.2F * (1.0F + 1.5F * flash), null, GlowFx.argb(0.6F * light, 255, 20, 10));
		core.stream(column, widths, 1.0F, 6.0F, -t * 0.35F, GlowFx.argb(0.95F * light, 255, 50, 35));
		core.stream(column, widths, 0.5F, 4.0F, 0.37F - t * 0.6F, GlowFx.argb(light, 255, 190, 175));
		glow.ribbon(column, widths, 0.2F, null, GlowFx.argb(light, 255, 245, 240));

		for (int k = 0; k < 3; k++) {
			float sign = k % 2 == 0 ? 1.0F : -1.0F;
			Vector3f[] helix = new Vector3f[SEGMENTS + 1];
			float[] helixWidths = new float[SEGMENTS + 1];
			float[] alphas = new float[SEGMENTS + 1];
			for (int i = 0; i <= SEGMENTS; i++) {
				float f = i / (float) SEGMENTS;
				float distance = f * spanLength;
				float angle = k * Mth.TWO_PI / 3.0F + sign * (distance * Mth.TWO_PI / 7.0F + t * 0.12F);
				float radius = WIDTH * w * (0.5F + 0.25F * Mth.sin(distance * 0.8F + t * 0.2F + k));
				helix[i] = new Vector3f(column[i]).add(new Vector3f(u).mul(Mth.cos(angle) * radius)).add(new Vector3f(v).mul(Mth.sin(angle) * radius));
				helixWidths[i] = 0.16F * w;
				float pulse = Mth.sin(distance * 0.45F - t * 0.3F + k * 2.0F);
				alphas[i] = smooth(f / 0.1F) * (0.35F + 0.65F * pulse * pulse);
			}
			glow.ribbon(helix, helixWidths, 1.0F, alphas, GlowFx.argb(0.55F * light, 255, 60, 40));
		}
		drawFlow(glow, start, end, u, v, along, t, w, light, spanLength);

		float ring = ringScale(t);
		haze.plane(start, u, v, RING_RADIUS * 1.1F * ring, 0.0F, GlowFx.GLOW,GlowFx.argb(0.35F * light, 80, 0, 0));
		glow.plane(start, u, v, RING_RADIUS * ring, t * 0.03F + this.phase, GlowFx.RING,GlowFx.argb(0.95F * light, 255, 45, 30));
		glow.plane(start, u, v, RING_RADIUS * 0.8F * ring, -t * 0.05F + this.phase * 2.0F, GlowFx.RING,GlowFx.argb(0.6F * light, 255, 140, 120));
		glow.plane(start, u, v, RING_RADIUS * 0.62F * ring, 0.0F, GlowFx.SOFT_RING,GlowFx.argb(0.45F * light, 255, 25, 10));
		glow.billboard(start, 3.2F * ring, 0.0F, GlowFx.GLOW,GlowFx.argb(0.75F * light, 255, 30, 15));
		glow.billboard(start, 2.4F * w * (1.0F + 1.5F * flash) + 0.6F, t * 0.02F + this.phase, GlowFx.FLARE,GlowFx.argb(light, 255, 190, 175));

		haze.billboard(hit, 2.8F * w + 0.4F, 0.0F, GlowFx.GLOW,GlowFx.argb(0.4F * light, 90, 0, 0));
		glow.billboard(hit, 2.2F * w * (1.0F + flash), 0.0F, GlowFx.GLOW,GlowFx.argb(0.8F * light, 255, 40, 25));
		glow.billboard(hit, 1.6F * w + 2.5F * flash, -t * 0.05F + this.phase, GlowFx.FLARE,GlowFx.argb(light, 255, 210, 200));
		drawSparks(glow, hit, t, w, light);

		if (!Double.isNaN(this.ground)) {
			Vector3f flat = relative(new Vec3(this.origin.x, this.ground, this.origin.z), camera);
			Vector3f east = new Vector3f(1.0F, 0.0F, 0.0F);
			Vector3f south = new Vector3f(0.0F, 0.0F, 1.0F);
			for (int k = 0; k < 2; k++) {
				float wave = (t - k * 3.0F) / WAVE_TICKS;
				if (wave <= 0.0F || wave >= 1.0F) {
					continue;
				}
				float radius = 0.6F + 5.5F * (1.0F - (1.0F - wave) * (1.0F - wave) * (1.0F - wave));
				float fade = (1.0F - wave) * (1.0F - wave);
				Vector3f at = new Vector3f(flat).add(0.0F, 0.03F + k * 0.01F, 0.0F);
				glow.plane(at, east, south, radius, this.phase + k, k == 0 ? GlowFx.SOFT_RING : GlowFx.RING, GlowFx.argb(fade, 255, 50, 30));
			}
			for (int n = 1; n * QUAKE_EVERY < FULL_TICKS; n++) {
				float wave = (t - n * QUAKE_EVERY) / QUAKE_TICKS;
				if (wave <= 0.0F || wave >= 1.0F) {
					continue;
				}
				float radius = 0.5F + 3.0F * (1.0F - (1.0F - wave) * (1.0F - wave));
				float fade = (1.0F - wave) * (1.0F - wave) * 0.7F * light;
				Vector3f at = new Vector3f(flat).add(0.0F, 0.025F, 0.0F);
				glow.plane(at, east, south, radius, this.phase + n * 1.3F, n % 2 == 0 ? GlowFx.SOFT_RING : GlowFx.RING, GlowFx.argb(fade, 255, 60, 40));
			}
		}

		Vector3f anchor = Double.isNaN(this.ground) ? null : relative(new Vec3(target.x, this.ground, target.z), camera);
		float arcLight = Math.min(1.0F, light * 1.5F);
		for (Arc arc : this.arcs) {
			float alpha = (1.0F - (t - arc.born()) / ARC_TICKS) * arcLight;
			if (alpha <= 0.0F || (arc.ground() && (anchor == null || Math.abs(target.y - this.ground) > 3.0))) {
				continue;
			}
			Vector3f[] points = new Vector3f[arc.points().length];
			for (int i = 0; i < points.length; i++) {
				float[] p = arc.points()[i];
				points[i] = arc.ground()
						? new Vector3f(anchor).add(p[0], p[1], p[2])
						: new Vector3f(start).lerp(end, p[0]).add(new Vector3f(u).mul(p[1])).add(new Vector3f(v).mul(p[2]));
			}
			float[] arcWidths = new float[points.length];
			Arrays.fill(arcWidths, 1.0F);
			glow.ribbon(points, arcWidths, 0.32F, null, GlowFx.argb(0.7F * alpha, 255, 40, 25));
			glow.ribbon(points, arcWidths, 0.06F, null, GlowFx.argb(alpha, 255, 235, 225));
		}
	}

	private void drawFlow(GlowFx glow, Vector3f start, Vector3f end, Vector3f u, Vector3f v, Vector3f along, float t, float w, float light,
			float spanLength) {
		int first = Math.max(0, (int) Math.floor((t - PULSE_TRAVEL) / PULSE_EVERY));
		for (int n = first; n * PULSE_EVERY <= t; n++) {
			float k = (t - n * PULSE_EVERY) / PULSE_TRAVEL;
			if (k < 0.0F || k >= 1.0F) {
				continue;
			}
			float f = k * k;
			Vector3f at = new Vector3f(start).lerp(end, f);
			float radius = WIDTH * w * (0.9F + 0.6F * f);
			float alpha = 0.75F * light * (1.0F - k) * smooth(k / 0.15F);
			glow.plane(at, u, v, radius, n * 1.7F + this.phase, GlowFx.RING, GlowFx.argb(alpha, 255, 80, 60));
			glow.plane(at, u, v, radius * 0.7F, -n * 1.1F, GlowFx.SOFT_RING, GlowFx.argb(alpha * 0.6F, 255, 170, 150));
		}
		for (int i = 0; i < MOTES; i++) {
			float f = mote(i, t)[0];
			float alpha = light * smooth(f / 0.08F) * smooth((1.0F - f) / 0.08F) * (0.55F + 0.45F * Mth.sin(t * 0.6F + i));
			if (alpha <= 0.01F) {
				continue;
			}
			Vector3f now = motePosition(i, t, start, end, u, v, w);
			Vector3f before = motePosition(i, t - 1.5F, start, end, u, v, w);
			float size = 0.08F + 0.12F * hash(i, 2);
			if (now.distanceSquared(before) < 4.0F) {
				glow.line(before, now, size * 0.7F, GlowFx.argb(alpha * 0.6F, 255, 90, 60));
			}
			glow.billboard(now, size, 0.0F, GlowFx.GLOW, GlowFx.argb(alpha, 255, 170, 140));
		}
		for (int i = 0; i < NODES; i++) {
			float f = frac(t * 0.07F + i / (float) NODES + hash(i, 9));
			float alpha = light * smooth(f / 0.1F) * smooth((1.0F - f) / 0.1F);
			Vector3f at = new Vector3f(start).lerp(end, f);
			glow.billboard(at, 0.9F * w + 0.2F, t * 0.1F + i, GlowFx.FLARE, GlowFx.argb(alpha, 255, 220, 210));
			glow.billboard(at, 1.4F * w, 0.0F, GlowFx.GLOW, GlowFx.argb(alpha * 0.5F, 255, 90, 70));
		}
		float ring = ringScale(t);
		float reach = Math.min(FUNNEL_LENGTH, spanLength * 0.4F);
		for (int k = 0; k < FUNNEL_STRANDS; k++) {
			Vector3f[] strand = new Vector3f[9];
			float[] widths = new float[strand.length];
			float[] alphas = new float[strand.length];
			for (int j = 0; j < strand.length; j++) {
				float g = j / (float) (strand.length - 1);
				float radius = Mth.lerp(smooth(g), RING_RADIUS * ring * 0.9F, WIDTH * w * 0.6F);
				float angle = k * Mth.TWO_PI / FUNNEL_STRANDS + t * 0.15F + g * 2.5F + this.phase;
				strand[j] = new Vector3f(start).add(new Vector3f(along).mul(g * reach))
						.add(new Vector3f(u).mul(Mth.cos(angle) * radius)).add(new Vector3f(v).mul(Mth.sin(angle) * radius));
				widths[j] = 0.14F;
				alphas[j] = (1.0F - g * 0.7F) * (0.6F + 0.4F * Mth.sin(t * 0.4F + k + g * 3.0F));
			}
			glow.ribbon(strand, widths, 1.0F, alphas, GlowFx.argb(0.6F * light, 255, 50, 35));
		}
	}

	private float[] mote(int i, float t) {
		float f = frac(hash(i, 1) + t * (0.012F + 0.02F * hash(i, 3)));
		float spin = (0.15F + 0.2F * hash(i, 4)) * (i % 2 == 0 ? 1.0F : -1.0F);
		float angle = hash(i, 5) * Mth.TWO_PI + t * spin + f * 8.0F;
		return new float[]{f, angle};
	}

	private Vector3f motePosition(int i, float t, Vector3f start, Vector3f end, Vector3f u, Vector3f v, float w) {
		float[] mote = mote(i, t);
		float radius = WIDTH * w * (0.55F + 0.9F * hash(i, 6));
		return new Vector3f(start).lerp(end, mote[0]).add(new Vector3f(u).mul(Mth.cos(mote[1]) * radius))
				.add(new Vector3f(v).mul(Mth.sin(mote[1]) * radius));
	}

	private void drawSparks(GlowFx glow, Vector3f hit, float t, float w, float light) {
		if (w < 0.3F) {
			return;
		}
		int newest = (int) t;
		for (int n = Math.max(0, newest - (int) SPARK_LIFE); n <= newest; n++) {
			float age = t - n;
			if (age < 0.0F || age >= SPARK_LIFE) {
				continue;
			}
			for (int j = 0; j < SPARKS_PER_TICK; j++) {
				int id = n * SPARKS_PER_TICK + j;
				float heading = hash(id, 11) * Mth.TWO_PI;
				float rise = 0.3F + 0.7F * hash(id, 12);
				float speed = 0.25F + 0.25F * hash(id, 13);
				Vector3f now = spark(hit, heading, rise, speed, age);
				Vector3f before = spark(hit, heading, rise, speed, Math.max(0.0F, age - 1.0F));
				float life = 1.0F - age / SPARK_LIFE;
				int green = Math.round(60 + 180 * life);
				glow.line(before, now, 0.05F, GlowFx.argb(life * light, 255, green, Math.round(40 + 160 * life * life)));
			}
		}
	}

	private static Vector3f spark(Vector3f origin, float heading, float rise, float speed, float age) {
		float flat = (float) Math.sqrt(1.0F - rise * rise);
		return new Vector3f(origin).add(Mth.cos(heading) * flat * speed * age, rise * speed * age - 0.03F * age * age,
				Mth.sin(heading) * flat * speed * age);
	}

	private static float frac(float x) {
		return x - (float) Math.floor(x);
	}

	private float hash(int a, int b) {
		int h = a * 374761393 + b * 668265263 + this.seed * 1442695041;
		h = (h ^ (h >>> 13)) * 1274126177;
		h ^= h >>> 16;
		return (h & 0xFFFFFF) / (float) 0x1000000;
	}

	private static float smooth(float x) {
		float k = Mth.clamp(x, 0.0F, 1.0F);
		return k * k * (3.0F - 2.0F * k);
	}

	private static Vector3f relative(Vec3 point, Vec3 camera) {
		return new Vector3f((float) (point.x - camera.x), (float) (point.y - camera.y), (float) (point.z - camera.z));
	}

	void submit(Minecraft mc, PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector) {
		if (victimAlpha(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) <= 0.0F) {
			return;
		}
		Vec3 cameraPos = camera.pos;
		poseStack.pushPose();
		poseStack.translate(this.origin.x - cameraPos.x, this.origin.y - cameraPos.y, this.origin.z - cameraPos.z);
		mc.getEntityRenderDispatcher().submit(this.state, camera, 0.0, 0.0, 0.0, poseStack, StatueCollector.wrap(collector, this::renderType));
		poseStack.popPose();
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
		float t = this.age + partialTick;
		return new Matrix4f(
				0.0F, 0.0F, 0.0F, 1.0F,
				-1.0E4F, 0.0F, 0.0F, victimAlpha(partialTick),
				isSkin ? TINT * brightness(t) * Math.min(1.0F, width(t) * 2.0F) : 0.0F, 0.0F, 0.0F, 0.0F,
				0.0F, 0.0F, 0.0F, 0.0F);
	}

	private float victimAlpha(float partialTick) {
		return Mth.clamp((RAGDOLL_TICKS + FADE_TICKS - this.age - partialTick) / FADE_TICKS, 0.0F, 1.0F);
	}

	private record Arc(float[][] points, boolean ground, int born) {
	}
}
