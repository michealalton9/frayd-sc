package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

final class GgsWord {
	private static final String[][] GLYPHS = {
			{".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###."},
			{".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###."},
			{".####", "#....", ".###.", "....#", "####."}};
	private static final int GLYPH_HEIGHT = 7;
	private static final int GLYPH_GAP = 1;
	private static final int MIN_SCALE = 3;
	private static final int MAX_SCALE = 6;
	private static final int MAX_LAYERS = 5;
	private static final double POWER = 1.5;
	private static final double GRAVITY = 2.0;
	private static final float EXPLOSION_VOLUME = 4.0F;
	private static final float EXPLOSION_PITCH = 0.6F;
	private static final double HEIGHT = 3.0;
	private static final float PITCH = SkinPixels.SCALE * 1.35F;
	private static final int LAUNCH_TICKS = 20;
	private static final int STAGGER_TICKS = 10;
	private static final int FLY_TICKS = 30;
	private static final int FORMED_TICKS = LAUNCH_TICKS + STAGGER_TICKS + FLY_TICKS;
	private static final int HOLD_TICKS = 100;
	private static final int FALL_SPREAD_TICKS = 12;
	private static final int FALL_FADE_DELAY = 20;
	private static final int FALL_FADE = 8;
	private static final float SWAY = 25.0F * Mth.DEG_TO_RAD;
	private static final float SWAY_SECONDS = 6.0F;
	private static final float TILT = 6.0F * Mth.DEG_TO_RAD;
	private static final float BOB = 0.025F;

	private final ClientLevel level;
	private final SkinBurst burst;
	private final Vec3 centre;
	private final float volume;
	private final float[][] slots;
	private final float[] rows;
	private final int[] depart;
	private final int[] fallStart;
	private final double[][] start;
	private final float[] arc;
	private final float[] bobPhase;
	private float facing;
	private float textLight = 1.0F;
	private int age;
	private boolean chimed;

	GgsWord(ClientLevel level, Vec3 feet, SkinPixels.Pixels pixels, LocalPlayer player, float volume, Random random) {
		this.level = level;
		this.burst = new SkinBurst(level, feet, pixels, POWER, GRAVITY, random);
		this.centre = feet.add(0.0, HEIGHT, 0.0);
		this.volume = volume;
		int count = this.burst.count;
		this.slots = new float[count][];
		this.rows = new float[count];
		this.depart = new int[count];
		this.fallStart = new int[count];
		this.start = new double[count][];
		this.arc = new float[count];
		this.bobPhase = new float[count];
		Vec3 eyes = player == null ? feet.add(0.0, 1.6, -4.0) : player.getEyePosition();
		this.facing = (float) Math.atan2(eyes.x - this.centre.x, eyes.z - this.centre.z);
		assign(pixels, random);
		for (int i = 0; i < count; i++) {
			this.depart[i] = LAUNCH_TICKS + random.nextInt(STAGGER_TICKS + 1);
			this.fallStart[i] = FORMED_TICKS + HOLD_TICKS + Math.round(this.rows[i] * FALL_SPREAD_TICKS);
			this.arc[i] = 0.4F + random.nextFloat() * 0.8F;
			this.bobPhase[i] = random.nextFloat() * Mth.TWO_PI;
		}
		play(SoundEvents.GENERIC_EXPLODE.value(), EXPLOSION_VOLUME, EXPLOSION_PITCH);
	}

	private void assign(SkinPixels.Pixels pixels, Random random) {
		int count = this.burst.count;
		int scale = MIN_SCALE;
		List<int[]> cells = cells(scale);
		while (cells.size() * MAX_LAYERS < count && scale < MAX_SCALE) {
			scale++;
			cells = cells(scale);
		}
		int columns = columns() * scale;
		int rowCount = GLYPH_HEIGHT * scale;
		int layers = Math.clamp((count + cells.size() - 1) / Math.max(1, cells.size()), 1, MAX_LAYERS);
		List<Integer> order = new ArrayList<>();
		for (int layer = 0; layer < layers; layer++) {
			order.add(layer);
		}
		order.sort(Comparator.comparingDouble(layer -> Math.abs(layer - (layers - 1) / 2.0)));
		List<float[]> chosen = new ArrayList<>();
		for (int layer : order) {
			List<int[]> shuffled = new ArrayList<>(cells);
			Collections.shuffle(shuffled, random);
			for (int[] cell : shuffled) {
				if (chosen.size() >= count) {
					break;
				}
				chosen.add(new float[]{
						(cell[0] - (columns - 1) / 2.0F) * PITCH,
						(cell[1] - (rowCount - 1) / 2.0F) * PITCH,
						(layer - (layers - 1) / 2.0F) * PITCH,
						cell[1] / (float) Math.max(1, rowCount - 1)});
			}
		}
		chosen.sort(Comparator.comparingDouble(slot -> slot[0]));
		float rightX = Mth.cos(this.facing);
		float rightZ = -Mth.sin(this.facing);
		Integer[] indices = new Integer[count];
		for (int i = 0; i < count; i++) {
			indices[i] = i;
		}
		Arrays.sort(indices, Comparator.comparingDouble(i -> pixels.x[i] * rightX + pixels.z[i] * rightZ));
		for (int k = 0; k < count; k++) {
			int i = indices[k];
			if (k < chosen.size()) {
				float[] slot = chosen.get(k);
				this.slots[i] = new float[]{slot[0], slot[1], slot[2]};
				this.rows[i] = slot[3];
			} else {
				this.rows[i] = 0.0F;
			}
		}
	}

	private static int columns() {
		int columns = 0;
		for (int g = 0; g < GLYPHS.length; g++) {
			columns += GLYPHS[g][0].length() + (g > 0 ? GLYPH_GAP : 0);
		}
		return columns;
	}

	private static List<int[]> cells(int scale) {
		List<int[]> cells = new ArrayList<>();
		int left = 0;
		for (String[] glyph : GLYPHS) {
			for (int row = 0; row < glyph.length; row++) {
				String line = glyph[row];
				int fromBottom = glyph.length - 1 - row;
				for (int column = 0; column < line.length(); column++) {
					if (line.charAt(column) != '#') {
						continue;
					}
					for (int sx = 0; sx < scale; sx++) {
						for (int sy = 0; sy < scale; sy++) {
							cells.add(new int[]{(left + column) * scale + sx, fromBottom * scale + sy});
						}
					}
				}
			}
			left += glyph[0].length() + GLYPH_GAP;
		}
		return cells;
	}

	private void play(SoundEvent sound, float loudness, float pitch) {
		if (this.volume > 0.0F) {
			this.level.playLocalSound(this.centre.x, this.centre.y, this.centre.z, sound, SoundSource.PLAYERS, loudness * this.volume, pitch, false);
		}
	}

	boolean tick(ClientLevel current, LocalPlayer player) {
		if (current != this.level || player == null) {
			return false;
		}
		this.age++;
		this.textLight = 0.3F + 0.7F * this.level.getMaxLocalRawBrightness(BlockPos.containing(this.centre)) / 15.0F;
		if (this.age == LAUNCH_TICKS) {
			play(SoundEvents.ENCHANTMENT_TABLE_USE, 1.5F, 1.2F);
		}
		if (!this.chimed && this.age >= FORMED_TICKS) {
			this.chimed = true;
			play(SoundEvents.AMETHYST_BLOCK_CHIME, 2.0F, 1.0F);
		}
		boolean alive = false;
		Quaternionf turn = turn(this.age);
		for (int i = 0; i < this.burst.count; i++) {
			if (this.age < this.depart[i] || (this.slots[i] == null && this.age < this.depart[i] + FLY_TICKS)) {
				this.burst.step(i);
				if (this.age == this.depart[i] - 1 || this.slots[i] == null) {
					this.start[i] = new double[]{this.burst.x[i], this.burst.y[i], this.burst.z[i]};
				}
				alive = true;
				continue;
			}
			if (this.slots[i] == null) {
				continue;
			}
			if (this.age < this.fallStart[i]) {
				Vector3f at = flying(i, this.age, turn);
				this.burst.hold(i, this.centre.x + at.x, this.centre.y + at.y, this.centre.z + at.z);
				alive = true;
				continue;
			}
			if (this.age == this.fallStart[i]) {
				this.burst.drop(i, 0.0, 0.0, 0.0);
			}
			if (this.age - this.fallStart[i] < FALL_FADE_DELAY + FALL_FADE) {
				this.burst.step(i);
				alive = true;
			}
		}
		return alive;
	}

	private Quaternionf turn(float time) {
		float seconds = time / 20.0F;
		float sway = Mth.sin(seconds * Mth.TWO_PI / SWAY_SECONDS) * SWAY;
		float tilt = Mth.sin(seconds * Mth.TWO_PI / (SWAY_SECONDS * 1.7F) + 1.0F) * TILT;
		return new Quaternionf().rotationY(this.facing + sway).rotateX(tilt);
	}

	private Vector3f slot(int i, float time, Quaternionf turn) {
		float[] slot = this.slots[i];
		Vector3f at = turn.transform(new Vector3f(slot[0], slot[1], slot[2]));
		at.y += Mth.sin(time / 20.0F * 2.2F + this.bobPhase[i]) * BOB;
		return at;
	}

	private Vector3f flying(int i, float time, Quaternionf turn) {
		Vector3f target = slot(i, time, turn);
		float k = Mth.clamp((time - this.depart[i]) / FLY_TICKS, 0.0F, 1.0F);
		if (k >= 1.0F || this.start[i] == null) {
			return target;
		}
		float eased = k < 0.5F ? 4.0F * k * k * k : 1.0F - (float) Math.pow(-2.0F * k + 2.0F, 3.0) / 2.0F;
		Vector3f from = new Vector3f((float) (this.start[i][0] - this.centre.x), (float) (this.start[i][1] - this.centre.y),
				(float) (this.start[i][2] - this.centre.z));
		return from.lerp(target, eased).add(0.0F, Mth.sin(k * Mth.PI) * this.arc[i], 0.0F);
	}

	void render(VertexConsumer quads, PoseStack.Pose pose, Vec3 camera, float partialTick) {
		float time = this.age + partialTick;
		float target = (float) Math.atan2(camera.x - this.centre.x, camera.z - this.centre.z);
		this.facing += Mth.wrapDegrees((target - this.facing) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * 0.15F;
		Quaternionf turn = turn(time);
		for (int i = 0; i < this.burst.count; i++) {
			float alpha = 1.0F;
			float cx;
			float cy;
			float cz;
			float light = this.burst.light[i];
			boolean physics = time < this.depart[i] || (this.slots[i] != null && time >= this.fallStart[i]);
			if (this.slots[i] == null) {
				if (time >= this.depart[i] + FLY_TICKS) {
					continue;
				}
				physics = true;
				alpha = 1.0F - Mth.clamp((time - this.depart[i]) / FLY_TICKS, 0.0F, 1.0F);
			}
			if (physics) {
				cx = (float) (Mth.lerp(partialTick, this.burst.lastX[i], this.burst.x[i]) - camera.x);
				cy = (float) (Mth.lerp(partialTick, this.burst.lastY[i], this.burst.y[i]) - camera.y);
				cz = (float) (Mth.lerp(partialTick, this.burst.lastZ[i], this.burst.z[i]) - camera.z);
				if (this.slots[i] != null && time >= this.fallStart[i]) {
					alpha = 1.0F - Mth.clamp((time - this.fallStart[i] - FALL_FADE_DELAY) / FALL_FADE, 0.0F, 1.0F);
				}
			} else {
				Vector3f at = flying(i, time, turn);
				cx =(float) (this.centre.x + at.x - camera.x);
				cy = (float) (this.centre.y + at.y - camera.y);
				cz = (float) (this.centre.z + at.z - camera.z);
				light = this.textLight;
			}
			if (alpha <= 0.004F) {
				continue;
			}
			SkinBurst.cube(quads, pose, cx, cy, cz, this.burst.color[i], light, alpha);
		}
	}
}
