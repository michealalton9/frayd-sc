package com.dev.client.module.render;

import com.dev.client.text.TextRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

final class FlightPath {
	private static final double SPACING = 75.0;
	private static final double RADIUS = 3.75;
	private static final int AHEAD = 6;
	private static final int SAMPLES = 16;
	private static final double CLEARANCE = 1.5;
	private static final double TARGET_LIFT = 4.0;
	private static final float FADE_IN = 0.4F;
	private static final float FADE_OUT = 0.75F;
	private static final float MOVE_RATE = 8.0F;
	private static final int SEGMENTS = 48;
	private static final float BODY_WIDTH = 0.45F;
	private static final float HALO_WIDTH = 1.3F;
	private static final float CORE_WIDTH = 0.14F;
	private static final double GROW_DISTANCE = 200.0;
	private static final float LABEL_SCALE = 0.7F;
	private static final double LABEL_LIFT = 0.8;
	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);

	private final Map<String, Ring> rings = new HashMap<>();
	private final List<Label> labels = new ArrayList<>();
	private long lastNanos;

	void clear() {
		this.rings.clear();
		this.labels.clear();
		this.lastNanos = 0L;
	}

	void tick(ClientLevel level, Vec3 eyes, List<Path> paths) {
		for (Ring ring : this.rings.values()) {
			ring.seen = false;
		}
		this.labels.clear();
		for (Path path : paths) {
			BoundingBox box = path.box();
			Vec3 target = new Vec3((box.minX() + box.maxX() + 1) / 2.0, box.maxY() + 1 + TARGET_LIFT, (box.minZ() + box.maxZ() + 1) / 2.0);
			Vec3 offset = eyes.subtract(target);
			double length = offset.length();
			if (length < SPACING) {
				continue;
			}
			Vec3 direction = offset.scale(1.0 / length);
			Vec3 normal = direction.scale(-1.0);
			Basis basis = Basis.of(normal);
			int last = (int) Math.floor(length / SPACING);
			int first = Math.max(1, last - AHEAD + 1);
			for (int k = first; k <= last + 1; k++) {
				double distance = k * SPACING;
				boolean ahead = distance < length;
				String key = path.key() + "#" + k;
				Ring ring = this.rings.get(key);
				if (ring == null && !ahead) {
					continue;
				}
				Vec3 center = unblock(level, target.add(direction.scale(distance)), basis);
				if (ring == null) {
					ring = new Ring(center);
					this.rings.put(key, ring);
				}
				ring.target = center;
				ring.basis = basis;
				ring.ahead = ahead;
				ring.seen = true;
				ring.rgb = path.rgb();
				ring.fade = path.fade();
			}
			if (path.label() != null) {
				this.labels.add(new Label(path.key() + "#" + last, path.label(), path.rgb(), path.fade()));
			}
		}
		for (Ring ring : this.rings.values()) {
			if (!ring.seen) {
				ring.ahead = false;
			}
		}
	}

	private static Vec3 unblock(ClientLevel level, Vec3 center, Basis basis) {
		Vec3[] offsets = new Vec3[SAMPLES + 1];
		offsets[0] = Vec3.ZERO;
		boolean blocked = false;
		for (int i = 0; i <= SAMPLES; i++) {
			if (i > 0) {
				double angle = (i - 1) * Math.PI * 2.0 / SAMPLES;
				offsets[i] = basis.right().scale(Math.cos(angle) * RADIUS).add(basis.up().scale(Math.sin(angle) * RADIUS));
			}
			if (!blocked && solid(level, center.add(offsets[i]))) {
				blocked = true;
			}
		}
		if (!blocked) {
			return center;
		}
		double needed = center.y;
		for (Vec3 offset : offsets) {
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(center.x + offset.x), Mth.floor(center.z + offset.z));
			needed = Math.max(needed, top + CLEARANCE - offset.y);
		}
		return new Vec3(center.x, needed, center.z);
	}

	private static boolean solid(ClientLevel level, Vec3 point) {
		BlockPos pos = BlockPos.containing(point);
		BlockState state = level.getBlockState(pos);
		return !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
	}

	void render(Vec3 camera, Quaternionf view) {
		long now = System.nanoTime();
		float delta = this.lastNanos == 0L ? 0.0F : Math.min(0.25F, (now - this.lastNanos) / 1.0e9F);
		this.lastNanos = now;
		if (this.rings.isEmpty()) {
			return;
		}
		double move = 1.0 - Math.exp(-MOVE_RATE * delta);
		MultiBufferSource buffers = WorldBuffers.get();
		GlowFx haze = new GlowFx(buffers.getBuffer(WorldRenderTypes.RAY_HAZE), view);
		GlowFx glow = new GlowFx(buffers.getBuffer(WorldRenderTypes.RAY_GLOW), view);
		Iterator<Ring> iterator = this.rings.values().iterator();
		while (iterator.hasNext()) {
			Ring ring = iterator.next();
			ring.alpha = Mth.clamp(ring.alpha + (ring.ahead ? delta / FADE_IN : -delta / FADE_OUT), 0.0F, 1.0F);
			if (!ring.ahead && ring.alpha <= 0.0F) {
				iterator.remove();
				continue;
			}
			ring.shown = ring.shown.add(ring.target.subtract(ring.shown).scale(move));
			draw(haze, glow, ring, camera);
		}
	}

	private static void draw(GlowFx haze, GlowFx glow, Ring ring, Vec3 camera) {
		float alpha = ring.alpha * ring.fade;
		if (alpha <= 0.0F) {
			return;
		}
		Vec3 center = ring.shown.subtract(camera);
		float grow = (float) Math.max(1.0, center.length() / GROW_DISTANCE);
		Vector3f[] points = new Vector3f[SEGMENTS + 1];
		for (int i = 0; i <= SEGMENTS; i++) {
			double angle = i * Math.PI * 2.0 / SEGMENTS;
			Vec3 point = center.add(ring.basis.right().scale(Math.cos(angle) * RADIUS)).add(ring.basis.up().scale(Math.sin(angle) * RADIUS));
			points[i] = new Vector3f((float) point.x, (float) point.y, (float) point.z);
		}
		int red = ring.rgb >> 16 & 0xFF;
		int green = ring.rgb >> 8 & 0xFF;
		int blue = ring.rgb & 0xFF;
		glow.ribbon(points, widths(HALO_WIDTH * grow), 1.0F, null, GlowFx.argb(0.3F * alpha, red, green, blue));
		haze.ribbon(points, widths(BODY_WIDTH * grow), 1.0F, null, GlowFx.argb(0.85F * alpha, red, green, blue));
		glow.ribbon(points, widths(CORE_WIDTH * grow), 1.0F, null,
				GlowFx.argb(0.7F * alpha, (red + 255 * 3) / 4, (green + 255 * 3) / 4, (blue + 255 * 3) / 4));
	}

	private static float[] widths(float width) {
		float[] widths = new float[SEGMENTS + 1];
		Arrays.fill(widths, width);
		return widths;
	}

	void renderLabels(GuiGraphics graphics) {
		TextRenderer text = TextRenderer.hud().scaled(LABEL_SCALE);
		for (Label label : this.labels) {
			Ring ring = this.rings.get(label.ring());
			if (ring == null) {
				continue;
			}
			int alpha = Math.round(255 * ring.alpha * label.fade());
			if (alpha < 8) {
				continue;
			}
			double[] gui = ScreenProjection.toGui(ring.shown.add(0.0, RADIUS + LABEL_LIFT, 0.0));
			if (gui == null) {
				continue;
			}
			int width = text.width(label.text());
			text.draw(graphics, label.text(), (int) Math.round(gui[0] - width / 2.0), (int) Math.round(gui[1] - text.lineHeight()),
					alpha << 24 | label.rgb() & 0xFFFFFF, true);
		}
	}

	record Path(String key, BoundingBox box, int rgb, float fade, String label) {
	}

	private record Label(String ring, String text, int rgb, float fade) {
	}

	private record Basis(Vec3 right, Vec3 up) {
		static Basis of(Vec3 normal) {
			Vec3 right = normal.cross(UP);
			if (right.lengthSqr() < 1.0E-6) {
				right = new Vec3(1.0, 0.0, 0.0);
			}
			right = right.normalize();
			return new Basis(right, right.cross(normal).normalize());
		}
	}

	private static final class Ring {
		private Vec3 shown;
		private Vec3 target;
		private Basis basis;
		private boolean ahead;
		private boolean seen;
		private float alpha;
		private int rgb;
		private float fade;

		private Ring(Vec3 center) {
			this.shown = center;
			this.target = center;
		}
	}
}
