package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.Random;

final class SkinBurst {
	static final int LIFETIME = 200;
	private static final int FADE = 20;
	private static final double FADE_RANGE_SQR = 16.0 * 16.0;
	private static final double CENTER_HEIGHT = 1.0;
	private static final double TNT_DIAMETER = 8.0;
	private static final double GRAVITY = 0.04;
	private static final double DRAG = 0.98;
	private static final double BOUNCE = 0.3;
	private static final double FRICTION = 0.7;
	private static final double REST_SPEED_SQR = 1.0E-4;
	private static final float HALF = SkinPixels.SCALE / 2.0F;
	private static final float[] SHADE = {0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F};

	private final ClientLevel level;
	private final double gravity;
	final int count;
	final double[] x;
	final double[] y;
	final double[] z;
	final double[] lastX;
	final double[] lastY;
	final double[] lastZ;
	private final double[] vx;
	private final double[] vy;
	private final double[] vz;
	final int[] color;
	final float[] light;
	private final int[] fadeStart;
	private final boolean[] resting;
	private final boolean[] gone;
	private final double[] gravityScale;
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private int alive;
	private int age;

	SkinBurst(ClientLevel level, Vec3 feet, SkinPixels.Pixels pixels, double power, double gravity, Random random) {
		this.level = level;
		this.gravity = gravity;
		this.count = pixels.count;
		this.alive = this.count;
		this.x = new double[this.count];
		this.y = new double[this.count];
		this.z = new double[this.count];
		this.lastX = new double[this.count];
		this.lastY = new double[this.count];
		this.lastZ = new double[this.count];
		this.vx = new double[this.count];
		this.vy = new double[this.count];
		this.vz = new double[this.count];
		this.color = new int[this.count];
		this.light = new float[this.count];
		this.fadeStart = new int[this.count];
		this.resting = new boolean[this.count];
		this.gone = new boolean[this.count];
		this.gravityScale = new double[this.count];
		Arrays.fill(this.gravityScale, 1.0);
		for (int i = 0; i < this.count; i++) {
			double dx = pixels.x[i];
			double dy = pixels.y[i] - CENTER_HEIGHT;
			double dz = pixels.z[i];
			double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (length < 1.0E-4) {
				dx = random.nextGaussian();
				dy = random.nextGaussian();
				dz = random.nextGaussian();
				length = Math.max(1.0E-4, Math.sqrt(dx * dx + dy * dy + dz * dz));
			}
			double knockback = Math.max(0.0, 1.0 - length / TNT_DIAMETER);
			double speed = power * knockback * (0.7 + random.nextDouble() * 0.3);
			double jitter = 0.05 * power;
			this.x[i] = this.lastX[i] = feet.x + pixels.x[i];
			this.y[i] = this.lastY[i] = feet.y + pixels.y[i];
			this.z[i] = this.lastZ[i] = feet.z + pixels.z[i];
			this.vx[i] = dx / length * speed + random.nextGaussian() * jitter;
			this.vy[i] = dy / length * speed + random.nextGaussian() * jitter;
			this.vz[i] = dz / length * speed + random.nextGaussian() * jitter;
			this.color[i] = pixels.color[i];
			this.light[i] = light(this.x[i], this.y[i], this.z[i]);
			this.fadeStart[i] = -1;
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
		for (int i = 0; i < this.count; i++) {
			if (this.gone[i]) {
				continue;
			}
			this.lastX[i] = this.x[i];
			this.lastY[i] = this.y[i];
			this.lastZ[i] = this.z[i];
			if (this.fadeStart[i] < 0 && player.distanceToSqr(this.x[i], this.y[i], this.z[i]) > FADE_RANGE_SQR) {
				this.fadeStart[i] = this.age;
			}
			if (this.fadeStart[i] >= 0 && this.age - this.fadeStart[i] >= FADE) {
				this.gone[i] = true;
				this.alive--;
				continue;
			}
			if (!this.resting[i]) {
				move(i);
				this.light[i] = light(this.x[i], this.y[i], this.z[i]);
			}
		}
		return this.alive > 0;
	}

	void step(int i) {
		this.lastX[i] = this.x[i];
		this.lastY[i] = this.y[i];
		this.lastZ[i] = this.z[i];
		if (!this.resting[i]) {
			move(i);
			this.light[i] = light(this.x[i], this.y[i], this.z[i]);
		}
	}

	void hold(int i, double px, double py, double pz) {
		this.lastX[i] = this.x[i];
		this.lastY[i] = this.y[i];
		this.lastZ[i] = this.z[i];
		this.x[i] = px;
		this.y[i] = py;
		this.z[i] = pz;
	}

	void drop(int i, double velocityX, double velocityY, double velocityZ) {
		this.lastX[i] = this.x[i];
		this.lastY[i] = this.y[i];
		this.lastZ[i] = this.z[i];
		this.vx[i] = velocityX;
		this.vy[i] = velocityY;
		this.vz[i] = velocityZ;
		this.resting[i] = false;
		this.light[i] = light(this.x[i], this.y[i], this.z[i]);
	}

	void gravity(int i, double scale) {
		this.gravityScale[i] = scale;
	}

	private void move(int i) {
		this.vy[i] -= GRAVITY * this.gravity * this.gravityScale[i];
		boolean grounded = false;
		double nextY = this.y[i] + this.vy[i];
		if (solid(this.x[i], nextY + Math.signum(this.vy[i]) * HALF, this.z[i])) {
			grounded = this.vy[i] < 0.0;
			this.vy[i] = -this.vy[i] * BOUNCE;
			if (Math.abs(this.vy[i]) < 0.04) {
				this.vy[i] = 0.0;
			}
		} else {
			this.y[i] = nextY;
		}
		double nextX = this.x[i] + this.vx[i];
		if (solid(nextX + Math.signum(this.vx[i]) * HALF, this.y[i], this.z[i])) {
			this.vx[i] = -this.vx[i] * BOUNCE;
		} else {
			this.x[i] = nextX;
		}
		double nextZ = this.z[i] + this.vz[i];
		if (solid(this.x[i], this.y[i], nextZ + Math.signum(this.vz[i]) * HALF)) {
			this.vz[i] = -this.vz[i] * BOUNCE;
		} else {
			this.z[i] = nextZ;
		}
		this.vx[i] *= DRAG;
		this.vy[i] *= DRAG;
		this.vz[i] *= DRAG;
		if (grounded) {
			this.vx[i] *= FRICTION;
			this.vz[i] *= FRICTION;
			if (this.vx[i] * this.vx[i] + this.vy[i] * this.vy[i] + this.vz[i] * this.vz[i] < REST_SPEED_SQR) {
				this.resting[i] = true;
			}
		}
	}

	private boolean solid(double px, double py, double pz) {
		this.pos.set(px, py, pz);
		BlockState state = this.level.getBlockState(this.pos);
		if (state.isAir()) {
			return false;
		}
		if (state.isCollisionShapeFullBlock(this.level, this.pos)) {
			return true;
		}
		VoxelShape shape = state.getCollisionShape(this.level, this.pos);
		if (shape.isEmpty()) {
			return false;
		}
		double lx = px - this.pos.getX();
		double ly = py - this.pos.getY();
		double lz = pz - this.pos.getZ();
		for (AABB box : shape.toAabbs()) {
			if (lx >= box.minX && lx <= box.maxX && ly >= box.minY && ly <= box.maxY && lz >= box.minZ && lz <= box.maxZ) {
				return true;
			}
		}
		return false;
	}

	private float light(double px, double py, double pz) {
		this.pos.set(px, py, pz);
		return 0.3F + 0.7F * this.level.getMaxLocalRawBrightness(this.pos) / 15.0F;
	}

	void render(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, float partialTick) {
		float time = this.age + partialTick;
		float lifeAlpha = Math.min(1.0F, (LIFETIME - time) / FADE);
		for (int i = 0; i < this.count; i++) {
			if (this.gone[i]) {
				continue;
			}
			float alpha = lifeAlpha;
			if (this.fadeStart[i] >= 0) {
				alpha = Math.min(alpha, 1.0F - (time - this.fadeStart[i]) / FADE);
			}
			if (alpha <= 0.004F) {
				continue;
			}
			float cx = (float) (this.lastX[i] + (this.x[i] - this.lastX[i]) * partialTick - camera.x);
			float cy = (float) (this.lastY[i] + (this.y[i] - this.lastY[i]) * partialTick - camera.y);
			float cz = (float) (this.lastZ[i] + (this.z[i] - this.lastZ[i]) * partialTick - camera.z);
			cube(quads, pose, cx, cy, cz, this.color[i], this.light[i], alpha);
		}
	}

	static void cube(VertexConsumer quads, PoseStack.Pose pose, float cx, float cy, float cz, int argb, float light, float alpha) {
		float x0 = cx - HALF;
		float x1 = cx + HALF;
		float y0 = cy - HALF;
		float y1 = cy + HALF;
		float z0 = cz - HALF;
		float z1 = cz + HALF;
		if (cy > 0.0F) {
			int c = shade(argb, light * SHADE[0], alpha);
			vertex(quads, pose, x0, y0, z0, c);
			vertex(quads, pose, x1, y0, z0, c);
			vertex(quads, pose, x1, y0, z1, c);
			vertex(quads, pose, x0, y0, z1, c);
		} else {
			int c = shade(argb, light * SHADE[1], alpha);
			vertex(quads, pose, x0, y1, z0, c);
			vertex(quads, pose, x0, y1, z1, c);
			vertex(quads, pose, x1, y1, z1, c);
			vertex(quads, pose, x1, y1, z0, c);
		}
		if (cz > 0.0F) {
			int c = shade(argb, light * SHADE[2], alpha);
			vertex(quads, pose, x1, y0, z0, c);
			vertex(quads, pose, x0, y0, z0, c);
			vertex(quads, pose, x0, y1, z0, c);
			vertex(quads, pose, x1, y1, z0, c);
		} else {
			int c = shade(argb, light * SHADE[3], alpha);
			vertex(quads, pose, x0, y0, z1, c);
			vertex(quads, pose, x1, y0, z1, c);
			vertex(quads, pose, x1, y1, z1, c);
			vertex(quads, pose, x0, y1, z1, c);
		}
		if (cx > 0.0F) {
			int c = shade(argb, light * SHADE[4], alpha);
			vertex(quads, pose, x0, y0, z0, c);
			vertex(quads, pose, x0, y0, z1, c);
			vertex(quads, pose, x0, y1, z1, c);
			vertex(quads, pose, x0, y1, z0, c);
		} else {
			int c = shade(argb, light * SHADE[5], alpha);
			vertex(quads, pose, x1, y0, z1, c);
			vertex(quads, pose, x1, y0, z0, c);
			vertex(quads, pose, x1, y1, z0, c);
			vertex(quads, pose, x1, y1, z1, c);
		}
	}

	private static void vertex(VertexConsumer quads, PoseStack.Pose pose, float x, float y, float z, int color) {
		quads.addVertex(pose, x, y, z).setColor(color);
	}

	private static int shade(int argb, float factor, float alpha) {
		int r = Math.min(255, (int) ((argb >> 16 & 0xFF) * factor));
		int g = Math.min(255, (int) ((argb >> 8 & 0xFF) * factor));
		int b = Math.min(255, (int) ((argb & 0xFF) * factor));
		int a = Math.max(0, Math.min(255, (int) (alpha * 255.0F)));
		return a << 24 | r << 16 | g << 8 | b;
	}
}
