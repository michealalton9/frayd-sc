package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class ExpirationDate {
	static final int LIFETIME = 40;
	private static final int WAVE_TICKS = 16;
	private static final int GLOW_TICKS = 4;
	private static final int FADE_DELAY = 5;
	private static final int FADE_TICKS = 15;
	private static final double SPEED_FACTOR = 0.6;
	private static final double LIFT = 0.15;
	private static final double JITTER = 0.02;
	private static final int ORBS = 36;
	private static final int FLASH_TICKS = 8;
	private static final int GLOW_RGB = 0xE6B3FF;
	private static final int DARK_RGB = 0x2A0F45;

	private final ClientLevel level;
	private final SkinBurst burst;
	private final Vec3 impact;
	private final int[] arrival;
	private final double[] impulseX;
	private final double[] impulseY;
	private final double[] impulseZ;
	private final double[] fall;
	private final boolean[] released;
	private final float orbChance;
	private final List<Orb> orbs = new ArrayList<>();
	private final Random random;
	private int age;

	ExpirationDate(ClientLevel level, Vec3 feet, SkinPixels.Pixels pixels, Hit hit, Random random) {
		this.level = level;
		this.random = random;
		this.burst = new SkinBurst(level, feet, pixels, 0.0, 1.0, random);
		this.impact = feet.add(hit.impact());
		int count = this.burst.count;
		this.arrival = new int[count];
		this.impulseX = new double[count];
		this.impulseY = new double[count];
		this.impulseZ = new double[count];
		this.fall = new double[count];
		this.released = new boolean[count];
		this.orbChance = count == 0 ? 0.0F : Math.min(1.0F, (float) ORBS / count);
		Vec3 dir = hit.direction().lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : hit.direction().normalize();
		Weapon weapon = hit.weapon();
		double push = weapon.base + hit.speed() * SPEED_FACTOR;
		double[] distance = new double[count];
		double farthest = 0.0;
		for (int i = 0; i < count; i++) {
			double rx = this.burst.x[i] - this.impact.x;
			double ry = this.burst.y[i] - this.impact.y;
			double rz = this.burst.z[i] - this.impact.z;
			double length = Math.sqrt(rx * rx + ry * ry + rz * rz);
			double dist = length;
			if (weapon.line) {
				double along = rx * dir.x + ry * dir.y + rz * dir.z;
				double px = rx - dir.x * along;
				double py = ry - dir.y * along;
				double pz = rz - dir.z * along;
				dist = Math.sqrt(px * px + py * py + pz * pz) + (along < 0.0 ? -along * 2.0 : 0.0);
			}
			distance[i] = dist;
			farthest = Math.max(farthest, dist);
			double influence = Math.exp(-dist * dist / (2.0 * weapon.sigma * weapon.sigma));
			double ux;
			double uy;
			double uz;
			if (length < 1.0E-3) {
				ux = random.nextGaussian();
				uy = random.nextGaussian();
				uz = random.nextGaussian();
				double norm = Math.max(1.0E-4, Math.sqrt(ux * ux + uy * uy + uz * uz));
				ux /= norm;
				uy /= norm;
				uz /= norm;
			} else {
				ux = rx / length;
				uy = ry / length;
				uz = rz / length;
			}
			double vx = dir.x * weapon.along + ux * weapon.radial;
			double vy = dir.y * weapon.along + uy * weapon.radial + LIFT;
			double vz = dir.z * weapon.along + uz * weapon.radial;
			double norm = Math.max(1.0E-4, Math.sqrt(vx * vx + vy * vy + vz * vz));
			double speed = push * influence * (0.75 + random.nextDouble() * 0.4);
			this.impulseX[i] = vx / norm * speed + random.nextGaussian() * JITTER * influence;
			this.impulseY[i] = vy / norm * speed + random.nextGaussian() * JITTER * influence;
			this.impulseZ[i] = vz / norm * speed + random.nextGaussian() * JITTER * influence;
			this.fall[i] = Mth.clamp(influence * 3.0, 0.0, 1.0);
		}
		double waveSpeed = Math.max(farthest / WAVE_TICKS, 0.02);
		for (int i = 0; i < count; i++) {
			this.arrival[i] = Math.min(WAVE_TICKS, (int) (distance[i] / waveSpeed));
		}
	}

	boolean tick(ClientLevel current, LocalPlayer player) {
		if (current != this.level || player == null) {
			return false;
		}
		this.age++;
		if (this.age >= LIFETIME) {
			return false;
		}
		int done = WAVE_TICKS + FADE_DELAY + FADE_TICKS;
		for (int i = 0; i < this.burst.count; i++) {
			if (this.age < this.arrival[i]) {
				this.burst.hold(i, this.burst.x[i], this.burst.y[i], this.burst.z[i]);
				continue;
			}
			if (this.age - this.arrival[i] > done) {
				continue;
			}
			if (!this.released[i]) {
				this.released[i] = true;
				this.burst.drop(i, this.impulseX[i], this.impulseY[i], this.impulseZ[i]);
				this.burst.gravity(i, this.fall[i]);
				if (this.random.nextFloat() < this.orbChance) {
					spawnOrb(i);
				}
			}
			this.burst.step(i);
		}
		this.orbs.removeIf(orb -> !orb.tick());
		return true;
	}

	private void spawnOrb(int i) {
		double rx = this.burst.x[i] - this.impact.x;
		double ry = this.burst.y[i] - this.impact.y;
		double rz = this.burst.z[i] - this.impact.z;
		double length = Math.max(1.0E-3, Math.sqrt(rx * rx + ry * ry + rz * rz));
		Orb orb = new Orb();
		orb.x = orb.lastX = this.burst.x[i];
		orb.y = orb.lastY = this.burst.y[i];
		orb.z = orb.lastZ = this.burst.z[i];
		orb.vx = rx / length * 0.05 + this.random.nextGaussian() * 0.01;
		orb.vy = ry / length * 0.05 + 0.035 + this.random.nextGaussian() * 0.01;
		orb.vz = rz / length * 0.05 + this.random.nextGaussian() * 0.01;
		orb.life = 12 + this.random.nextInt(9);
		orb.radius = 0.12F + this.random.nextFloat() * 0.13F;
		this.orbs.add(orb);
	}

	void render(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, float partialTick) {
		float time = this.age + partialTick;
		float lifeAlpha = Math.min(1.0F, (LIFETIME - time) / 4.0F);
		for (int i = 0; i < this.burst.count; i++) {
			float since = time - this.arrival[i];
			int color = this.burst.color[i];
			float light = this.burst.light[i];
			float alpha = lifeAlpha;
			if (since >= 0.0F) {
				float glow = 1.0F - Math.min(1.0F, since / GLOW_TICKS);
				color = mix(color, GLOW_RGB, 0.75F * glow);
				float dark = Mth.clamp((since - GLOW_TICKS) / (FADE_DELAY + FADE_TICKS), 0.0F, 1.0F);
				color = mix(color, DARK_RGB, 0.55F * dark * dark * (3.0F - 2.0F * dark));
				light = Math.max(light, glow);
				alpha = Math.min(alpha, 1.0F - Mth.clamp((since - FADE_DELAY) / FADE_TICKS, 0.0F, 1.0F));
			}
			if (alpha <= 0.004F) {
				continue;
			}
			float cx = (float) (this.burst.lastX[i] + (this.burst.x[i] - this.burst.lastX[i]) * partialTick - camera.x);
			float cy = (float) (this.burst.lastY[i] + (this.burst.y[i] - this.burst.lastY[i]) * partialTick - camera.y);
			float cz = (float) (this.burst.lastZ[i] + (this.burst.z[i] - this.burst.lastZ[i]) * partialTick - camera.z);
			SkinBurst.cube(quads, pose, cx, cy, cz, color, light, alpha);
		}
	}

	void renderGlow(VertexConsumer additive, Quaternionf view, Vec3 camera, float partialTick) {
		GlowFx glow = new GlowFx(additive, view);
		float time = this.age + partialTick;
		if (time < FLASH_TICKS) {
			float t = time / FLASH_TICKS;
			Vector3f center = new Vector3f((float) (this.impact.x - camera.x), (float) (this.impact.y - camera.y), (float) (this.impact.z - camera.z));
			glow.billboard(center, 0.3F + 0.9F * t, 0.0F, GlowFx.GLOW, GlowFx.argb((1.0F - t) * 0.9F, 210, 140, 255));
			glow.billboard(center, 0.2F + 0.4F * t, time * 0.2F, GlowFx.FLARE, GlowFx.argb((1.0F - t) * 0.8F, 255, 235, 255));
		}
		for (int i = 0; i < this.burst.count; i += 3) {
			float since = time - this.arrival[i];
			if (since < 0.0F || since > GLOW_TICKS) {
				continue;
			}
			float strength = 1.0F - since / GLOW_TICKS;
			Vector3f at = new Vector3f(
					(float) (this.burst.lastX[i] + (this.burst.x[i] - this.burst.lastX[i]) * partialTick - camera.x),
					(float) (this.burst.lastY[i] + (this.burst.y[i] - this.burst.lastY[i]) * partialTick - camera.y),
					(float) (this.burst.lastZ[i] + (this.burst.z[i] - this.burst.lastZ[i]) * partialTick - camera.z));
			glow.billboard(at, 0.09F, 0.0F, GlowFx.GLOW, GlowFx.argb(0.35F * strength, 200, 120, 255));
		}
		for (Orb orb : this.orbs) {
			float t = (orb.age + partialTick) / orb.life;
			float alpha = Math.min(1.0F, t * 5.0F) * (1.0F - t);
			if (alpha <= 0.0F) {
				continue;
			}
			Vector3f at = new Vector3f((float) (orb.lastX + (orb.x - orb.lastX) * partialTick - camera.x),
					(float) (orb.lastY + (orb.y - orb.lastY) * partialTick - camera.y),
					(float) (orb.lastZ + (orb.z - orb.lastZ) * partialTick - camera.z));
			glow.billboard(at, orb.radius, 0.0F, GlowFx.GLOW, GlowFx.argb(0.9F * alpha, 190, 110, 255));
			glow.billboard(at, orb.radius * 0.35F, 0.0F, GlowFx.GLOW, GlowFx.argb(0.6F * alpha, 255, 230, 255));
		}
	}

	private static int mix(int argb, int rgb, float amount) {
		if (amount <= 0.0F) {
			return argb;
		}
		int r = (int) Mth.lerp(amount, argb >> 16 & 0xFF, rgb >> 16 & 0xFF);
		int g = (int) Mth.lerp(amount, argb >> 8 & 0xFF, rgb >> 8 & 0xFF);
		int b = (int) Mth.lerp(amount, argb & 0xFF, rgb & 0xFF);
		return argb & 0xFF000000 | r << 16 | g << 8 | b;
	}

	static Weapon weapon(ItemStack stack) {
		if (stack.is(Items.MACE)) {
			return Weapon.MACE;
		}
		return stack.has(DataComponents.PIERCING_WEAPON) ? Weapon.SPEAR : Weapon.NORMAL;
	}

	enum Weapon {
		NORMAL(0.45, 0.16, 0.75, 0.55, false),
		MACE(0.85, 0.3, 0.45, 1.1, false),
		SPEAR(0.22, 0.34, 0.95, 0.15, true);

		final double sigma;
		final double base;
		final double along;
		final double radial;
		final boolean line;

		Weapon(double sigma, double base, double along, double radial, boolean line) {
			this.sigma = sigma;
			this.base = base;
			this.along = along;
			this.radial = radial;
			this.line = line;
		}
	}

	record Hit(Vec3 impact, Vec3 direction, double speed, Weapon weapon) {
	}

	private static final class Orb {
		double x;
		double y;
		double z;
		double lastX;
		double lastY;
		double lastZ;
		double vx;
		double vy;
		double vz;
		int age;
		int life;
		float radius;

		boolean tick() {
			this.lastX = this.x;
			this.lastY = this.y;
			this.lastZ = this.z;
			this.x += this.vx;
			this.y += this.vy;
			this.z += this.vz;
			this.vx *= 0.94;
			this.vy *= 0.94;
			this.vz *= 0.94;
			return ++this.age < this.life;
		}
	}
}
