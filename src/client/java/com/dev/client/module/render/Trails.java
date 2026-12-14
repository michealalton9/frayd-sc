package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ColorSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class Trails extends Module {
	private static final double MOVING_SPEED = 0.03;
	private static final double TELEPORT_DISTANCE = 8.0;
	private static final double MIN_SPACING = 0.05;
	private static final int SMOOTH_STEPS = 4;
	private static final long RAINBOW_CYCLE_MILLIS = 10_000L;
	private static final float GLOW_U0 = GlowFx.GLOW[0];
	private static final float GLOW_U1 = GlowFx.GLOW[2];
	private static final float GLOW_V = (GlowFx.GLOW[1] + GlowFx.GLOW[3]) / 2.0F;

	private final EnumSetting<Style> style = register(new EnumSetting<>("Style", Style.RIBBON));
	private final EnumSetting<ColorMode> colorMode = register(new EnumSetting<>("Color Mode", ColorMode.STATIC));
	private final ColorSetting color = register(new ColorSetting("Color", 0xFFFFB050).opaque());
	private final ColorSetting tailColor = register(new ColorSetting("Tail Color", 0xFFB050FF).opaque());
	private final NumberSetting rainbowSpeed = register(new NumberSetting("Rainbow Speed", 1, 0, 5, 0.1, "x"));
	private final NumberSetting fastSpeed = register(new NumberSetting("Fast Speed", 20, 5, 100, 1, " b/s"));
	private final NumberSetting length = register(new NumberSetting("Length", 2, 0.25, 10, 0.25, " s"));
	private final NumberSetting width = register(new NumberSetting("Width", 0.4, 0.05, 2, 0.05, " blocks"));
	private final NumberSetting lineWidth = register(new NumberSetting("Line Width", 2, 0.5, 6, 0.5, ""));
	private final NumberSetting twist = register(new NumberSetting("Twist", 1, 0.25, 4, 0.25, " turns/block"));
	private final NumberSetting ringSpacing = register(new NumberSetting("Ring Spacing", 0.8, 0.25, 3, 0.05, " blocks"));
	private final NumberSetting sparkles = register(new NumberSetting("Sparkle Amount", 2, 1, 6, 1, ""));
	private final NumberSetting height = register(new NumberSetting("Height", 0.9, 0, 1.8, 0.05, " blocks"));
	private final NumberSetting opacity = register(new NumberSetting("Opacity", 80, 5, 100, 5, "%"));
	private final BooleanSetting fade = register(new BooleanSetting("Fade", true));
	private final BooleanSetting glow = register(new BooleanSetting("Glow", true));
	private final BooleanSetting smooth = register(new BooleanSetting("Smooth", true));
	private final BooleanSetting onlyWhenMoving = register(new BooleanSetting("Only When Moving", true));
	private final BooleanSetting firstPerson = register(new BooleanSetting("First Person", true));
	private final NumberSetting nearFade = register(new NumberSetting("Near Fade", 1.5, 0, 5, 0.25, " blocks"));

	private final ArrayDeque<Point> points = new ArrayDeque<>();
	private ClientLevel level;
	private Vec3 lastPosition;
	private double travelled;

	public Trails() {
		super("Trails", Category.WORLD,
				"Leaves a fading trail behind you as you move: a ribbon, line, helix, rings, sparkles or a comet. Only you see it.");
		this.color.visibleWhen(() -> this.colorMode.get() == ColorMode.STATIC || this.colorMode.get() == ColorMode.GRADIENT);
		this.tailColor.visibleWhen(() -> this.colorMode.get() == ColorMode.GRADIENT);
		this.rainbowSpeed.visibleWhen(() -> this.colorMode.get() == ColorMode.RAINBOW);
		this.fastSpeed.visibleWhen(() -> this.colorMode.get() == ColorMode.SPEED);
		this.width.visibleWhen(() -> this.style.get() != Style.LINE);
		this.lineWidth.visibleWhen(() -> this.style.get() == Style.LINE);
		this.twist.visibleWhen(() -> this.style.get() == Style.HELIX);
		this.ringSpacing.visibleWhen(() -> this.style.get() == Style.RINGS);
		this.sparkles.visibleWhen(() -> this.style.get() == Style.SPARKLES || this.style.get() == Style.COMET);
		this.nearFade.visibleWhen(this.firstPerson::get);
	}

	@Override
	protected void onDisable() {
		this.points.clear();
		this.lastPosition = null;
		this.level = null;
		this.travelled = 0.0;
	}

	public void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null) {
			return;
		}
		Vec3 position = player.position();
		if (this.level != mc.level || this.lastPosition != null && this.lastPosition.distanceTo(position) > TELEPORT_DISTANCE) {
			this.points.clear();
		}
		this.level = mc.level;
		double speed = this.lastPosition == null ? 0.0 : this.lastPosition.distanceTo(position);
		this.lastPosition = position;
		long now = System.currentTimeMillis();
		prune(now);
		if (player.isSpectator() || this.onlyWhenMoving.get() && speed < MOVING_SPEED) {
			return;
		}
		Point last = this.points.peekLast();
		if (last != null) {
			double step = last.position.distanceTo(position);
			if (step < MIN_SPACING) {
				return;
			}
			this.travelled += step;
		}
		this.points.addLast(new Point(position, now, speed * 20.0, this.travelled, ThreadLocalRandom.current().nextLong()));
	}

	private void prune(long now) {
		long keep = (long) (this.length.get() * 1000.0);
		Iterator<Point> iterator = this.points.iterator();
		while (iterator.hasNext() && now - iterator.next().time > keep) {
			iterator.remove();
		}
	}

	public void render(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (!isEnabled() || player == null || mc.level == null || this.points.isEmpty() || player.isSpectator()) {
			return;
		}
		Camera camera = mc.gameRenderer.getMainCamera();
		boolean detached = camera.isDetached();
		if (!this.firstPerson.get() && !detached) {
			return;
		}
		long now = System.currentTimeMillis();
		prune(now);
		Point newest = this.points.peekLast();
		if (newest == null) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Trail trail = sample(player.getPosition(partialTick), newest, camera.position(), now);
		if (trail.count < 2) {
			return;
		}
		trail.shade(this, now, detached ? 0.0F : this.nearFade.get().floatValue());
		PoseStack.Pose pose = WorldBuffers.pose();
		VertexConsumer haze = WorldBuffers.get().getBuffer(WorldRenderTypes.RAY_HAZE);
		VertexConsumer additive = WorldBuffers.get().getBuffer(WorldRenderTypes.RAY_GLOW);
		Quaternionf view = camera.rotation();
		float w = this.width.get().floatValue();
		boolean glowing = this.glow.get();
		switch (this.style.get()) {
			case RIBBON -> {
				if (glowing) {
					strip(additive, pose, trail.positions, trail.colors, trail.alphas, w * 2.2F, 0.45F, 0.25F);
				}
				strip(haze, pose, trail.positions, trail.colors, trail.alphas, w, 1.0F, 0.25F);
			}
			case LINE -> {
				VertexConsumer lines = WorldBuffers.get().getBuffer(WorldRenderTypes.LINES);
				float lw = this.lineWidth.get().floatValue();
				for (int i = 0; i < trail.count - 1; i++) {
					int c = argb(trail.alphas[i + 1], trail.colors[i + 1]);
					if (c >>> 24 == 0) {
						continue;
					}
					WorldLines.segment(lines, pose, Vec3.ZERO, vec(trail.positions[i]), vec(trail.positions[i + 1]), c, lw);
				}
				if (glowing) {
					strip(additive, pose, trail.positions, trail.colors, trail.alphas, 0.12F, 0.5F, 1.0F);
				}
			}
			case HELIX -> renderHelix(trail, haze, additive, pose, w, glowing);
			case RINGS -> renderRings(trail, haze, additive, view, pose, w, glowing);
			case SPARKLES -> {
				strip(haze, pose, trail.positions, trail.colors, trail.alphas, w * 0.12F, 0.6F, 0.3F);
				renderSparkles(additive, view, w, now);
			}
			case COMET -> renderComet(trail, haze, additive, view, pose, w, glowing, now);
		}
	}

	private Trail sample(Vec3 head, Point newest, Vec3 camera, long now) {
		double lift = this.height.get();
		float span = (float) (this.length.get() * 1000.0);
		List<Vector3f> positions = new ArrayList<>();
		List<Float> ages = new ArrayList<>();
		List<Double> speeds = new ArrayList<>();
		List<Double> travels = new ArrayList<>();
		for (Point point : this.points) {
			positions.add(relative(point.position, lift, camera));
			ages.add((now - point.time) / span);
			speeds.add(point.speed);
			travels.add(point.travel);
		}
		double distance = newest.position.distanceTo(head);
		if (distance > 0.01) {
			positions.add(relative(head, lift, camera));
			ages.add(0.0F);
			speeds.add(newest.speed);
			travels.add(newest.travel + distance);
		}
		int raw = positions.size();
		if (!this.smooth.get() || raw < 3) {
			Trail trail = new Trail(raw);
			for (int i = 0; i < raw; i++) {
				trail.set(i, positions.get(i), ages.get(i), speeds.get(i), travels.get(i));
			}
			return trail;
		}
		Trail trail = new Trail((raw - 1) * SMOOTH_STEPS + 1);
		int index = 0;
		for (int i = 0; i < raw - 1; i++) {
			Vector3f p0 = positions.get(Math.max(0, i - 1));
			Vector3f p1 = positions.get(i);
			Vector3f p2 = positions.get(i + 1);
			Vector3f p3 = positions.get(Math.min(raw - 1, i + 2));
			for (int s = 0; s < SMOOTH_STEPS; s++) {
				float t = s / (float) SMOOTH_STEPS;
				trail.set(index++, catmullRom(p0, p1, p2, p3, t), Mth.lerp(t, ages.get(i), ages.get(i + 1)),
						Mth.lerp(t, speeds.get(i), speeds.get(i + 1)), Mth.lerp(t, travels.get(i), travels.get(i + 1)));
			}
		}
		trail.set(index, positions.get(raw - 1), ages.get(raw - 1), speeds.get(raw - 1), travels.get(raw - 1));
		return trail;
	}

	private static Vector3f catmullRom(Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, float t) {
		float t2 = t * t;
		float t3 = t2 * t;
		return new Vector3f(
				0.5F * (2.0F * p1.x + (-p0.x + p2.x) * t + (2.0F * p0.x - 5.0F * p1.x + 4.0F * p2.x - p3.x) * t2 + (-p0.x + 3.0F * p1.x - 3.0F * p2.x + p3.x) * t3),
				0.5F * (2.0F * p1.y + (-p0.y + p2.y) * t + (2.0F * p0.y - 5.0F * p1.y + 4.0F * p2.y - p3.y) * t2 + (-p0.y + 3.0F * p1.y - 3.0F * p2.y + p3.y) * t3),
				0.5F * (2.0F * p1.z + (-p0.z + p2.z) * t + (2.0F * p0.z - 5.0F * p1.z + 4.0F * p2.z - p3.z) * t2 + (-p0.z + 3.0F * p1.z - 3.0F * p2.z + p3.z) * t3));
	}

	private void renderHelix(Trail trail, VertexConsumer haze, VertexConsumer additive, PoseStack.Pose pose, float w, boolean glowing) {
		float turns = this.twist.get().floatValue() * Mth.TWO_PI;
		for (int strand = 0; strand < 2; strand++) {
			Vector3f[] wound = new Vector3f[trail.count];
			for (int i = 0; i < trail.count; i++) {
				Vector3f[] frame = frame(trail, i);
				float phase = (float) (trail.travels[i] * turns) + strand * Mth.PI;
				float radius = w * 0.5F;
				wound[i] = new Vector3f(trail.positions[i])
						.add(new Vector3f(frame[0]).mul(Mth.cos(phase) * radius))
						.add(new Vector3f(frame[1]).mul(Mth.sin(phase) * radius));
			}
			if (glowing) {
				strip(additive, pose, wound, trail.colors, trail.alphas, w * 0.7F, 0.4F, 0.3F);
			}
			strip(haze, pose, wound, trail.colors, trail.alphas, w * 0.25F, 1.0F, 0.3F);
		}
	}

	private void renderRings(Trail trail, VertexConsumer haze, VertexConsumer additive, Quaternionf view, PoseStack.Pose pose, float w,
			boolean glowing) {
		strip(haze, pose, trail.positions, trail.colors, trail.alphas, w * 0.1F, 0.7F, 0.3F);
		GlowFx body = new GlowFx(haze, view);
		GlowFx shine = new GlowFx(additive, view);
		double spacing = this.ringSpacing.get();
		for (int i = 1; i < trail.count; i++) {
			if (Math.floor(trail.travels[i] / spacing) == Math.floor(trail.travels[i - 1] / spacing)) {
				continue;
			}
			float alpha = trail.alphas[i];
			if (alpha <= 0.003F) {
				continue;
			}
			Vector3f[] frame = frame(trail, i);
			float grow = 0.55F + 0.45F * (1.0F - Mth.clamp(trail.ages[i], 0.0F, 1.0F));
			float radius = w * 1.1F * grow;
			body.plane(trail.positions[i], frame[0], frame[1], radius, 0.0F, GlowFx.SOFT_RING, argb(alpha * 0.9F, trail.colors[i]));
			if (glowing) {
				shine.plane(trail.positions[i], frame[0], frame[1], radius * 1.05F, 0.0F, GlowFx.RING, argb(alpha * 0.6F, trail.colors[i]));
			}
		}
	}

	private void renderSparkles(VertexConsumer additive, Quaternionf view, float w, long now) {
		GlowFx fx = new GlowFx(additive, view);
		Minecraft mc = Minecraft.getInstance();
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		boolean detached = mc.gameRenderer.getMainCamera().isDetached();
		float near = detached ? 0.0F : this.nearFade.get().floatValue();
		float span = (float) (this.length.get() * 1000.0);
		float baseAlpha = this.opacity.get().floatValue() / 100.0F;
		int amount = this.sparkles.get().intValue();
		int total = this.points.size();
		int index = 0;
		for (Point point : this.points) {
			float along = total <= 1 ? 1.0F : index / (float) (total - 1);
			index++;
			float age = Mth.clamp((now - point.time) / span, 0.0F, 1.0F);
			int rgb = rgb(along, point.speed, now);
			for (int k = 0; k < amount; k++) {
				long seed = point.seed + k * 0x9E3779B97F4A7C15L;
				float rx = unit(seed) * 2.0F - 1.0F;
				float ry = unit(seed >>> 7) * 2.0F - 1.0F;
				float rz = unit(seed >>> 14) * 2.0F - 1.0F;
				float twinkle = 0.6F + 0.4F * Mth.sin(now / 90.0F + unit(seed >>> 21) * Mth.TWO_PI);
				Vector3f center = relative(point.position, this.height.get(), camera)
						.add(rx * w * 0.7F, ry * w * 0.5F + age * 0.6F, rz * w * 0.7F);
				float alpha = baseAlpha * (this.fade.get() ? 1.0F - age : 1.0F) * twinkle * nearFactor(center, near);
				if (alpha <= 0.003F) {
					continue;
				}
				float size = w * 0.22F * (1.0F - age * 0.7F) * (0.6F + 0.8F * unit(seed >>> 28));
				fx.billboard(center, size, 0.0F, GlowFx.GLOW, argb(alpha, rgb));
				fx.billboard(center, size * 0.7F, now / 400.0F + k, GlowFx.FLARE, argb(alpha * 0.8F, 0xFFFFFF));
			}
		}
	}

	private void renderComet(Trail trail, VertexConsumer haze, VertexConsumer additive, Quaternionf view, PoseStack.Pose pose, float w,
			boolean glowing, long now) {
		if (glowing) {
			strip(additive, pose, trail.positions, trail.colors, trail.alphas, w * 2.6F, 0.5F, 0.05F);
		}
		strip(haze, pose, trail.positions, trail.colors, trail.alphas, w, 1.0F, 0.05F);
		strip(additive, pose, trail.positions, whites(trail.count), trail.alphas, w * 0.3F, 0.7F, 0.05F);
		renderSparkles(additive, view, w * 0.6F, now);
		int last = trail.count - 1;
		float alpha = trail.alphas[last];
		if (alpha > 0.003F) {
			GlowFx fx = new GlowFx(additive, view);
			fx.billboard(trail.positions[last], w * 1.6F, 0.0F, GlowFx.GLOW, argb(alpha, trail.colors[last]));
			fx.billboard(trail.positions[last], w * 1.2F, now / 600.0F, GlowFx.FLARE, argb(alpha * 0.9F, 0xFFFFFF));
		}
	}

	private static int[] whites(int count) {
		int[] colors = new int[count];
		java.util.Arrays.fill(colors, 0xFFFFFF);
		return colors;
	}

	private static Vector3f[] frame(Trail trail, int i) {
		Vector3f tangent = new Vector3f(trail.positions[Math.min(trail.count - 1, i + 1)]).sub(trail.positions[Math.max(0, i - 1)]);
		if (tangent.lengthSquared() < 1.0E-8F) {
			tangent.set(0.0F, 0.0F, 1.0F);
		}
		tangent.normalize();
		Vector3f right = new Vector3f(tangent).cross(0.0F, 1.0F, 0.0F);
		if (right.lengthSquared() < 1.0E-6F) {
			right.set(1.0F, 0.0F, 0.0F);
		}
		right.normalize();
		Vector3f up = new Vector3f(right).cross(tangent).normalize();
		return new Vector3f[] {right, up};
	}

	private static float nearFactor(Vector3f point, float near) {
		if (near <= 0.0F) {
			return 1.0F;
		}
		float distance = Mth.sqrt(point.x * point.x + point.z * point.z);
		float t = Mth.clamp((distance - near * 0.3F) / (near * 0.7F), 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}

	private static float unit(long seed) {
		long x = seed * 0xBF58476D1CE4E5B9L;
		x ^= x >>> 31;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}

	private static Vector3f relative(Vec3 position, double lift, Vec3 camera) {
		return new Vector3f((float) (position.x - camera.x), (float) (position.y + lift - camera.y), (float) (position.z - camera.z));
	}

	private static Vec3 vec(Vector3f point) {
		return new Vec3(point.x, point.y, point.z);
	}

	private static void strip(VertexConsumer consumer, PoseStack.Pose pose, Vector3f[] points, int[] colors, float[] alphas, float width,
			float alphaScale, float taperMin) {
		int count = points.length;
		Vector3f[] sides = new Vector3f[count];
		for (int i = 0; i < count; i++) {
			Vector3f tangent = new Vector3f(points[Math.min(count - 1, i + 1)]).sub(points[Math.max(0, i - 1)]);
			Vector3f side = new Vector3f(tangent).cross(points[i]);
			if (side.lengthSquared() < 1.0E-8F) {
				side.set(1.0F, 0.0F, 0.0F);
			}
			float taperScale = taperMin + (1.0F - taperMin) * (i / (float) (count - 1));
			sides[i] = side.normalize().mul(width * taperScale * 0.5F);
		}
		for (int i = 0; i < count - 1; i++) {
			int a = argb(alphas[i] * alphaScale, colors[i]);
			int b = argb(alphas[i + 1] * alphaScale, colors[i + 1]);
			if (a >>> 24 == 0 && b >>> 24 == 0) {
				continue;
			}
			Vector3f p = points[i];
			Vector3f q = points[i + 1];
			vertex(consumer, pose, new Vector3f(p).sub(sides[i]), GLOW_U0, a);
			vertex(consumer, pose, new Vector3f(p).add(sides[i]), GLOW_U1, a);
			vertex(consumer, pose, new Vector3f(q).add(sides[i + 1]), GLOW_U1, b);
			vertex(consumer, pose, new Vector3f(q).sub(sides[i + 1]), GLOW_U0, b);
		}
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Vector3f point, float u, int color) {
		consumer.addVertex(pose, point.x, point.y, point.z).setUv(u, GLOW_V).setColor(color);
	}

	private static int argb(float alpha, int rgb) {
		return Mth.clamp(Math.round(alpha * 255.0F), 0, 255) << 24 | rgb & 0xFFFFFF;
	}

	private int rgb(float along, double speed, long now) {
		return switch (this.colorMode.get()) {
			case STATIC -> this.color.get() & 0xFFFFFF;
			case GRADIENT -> mix(this.tailColor.get(), this.color.get(), along);
			case RAINBOW -> {
				double cycle = Math.floorMod(now, RAINBOW_CYCLE_MILLIS * 100L) / (double) RAINBOW_CYCLE_MILLIS * this.rainbowSpeed.get();
				float hue = (float) ((along * 0.6 + cycle) % 1.0);
				yield Color.HSBtoRGB(hue, 0.85F, 1.0F) & 0xFFFFFF;
			}
			case SPEED -> {
				float t = (float) Mth.clamp(speed / this.fastSpeed.get(), 0.0, 1.0);
				yield Color.HSBtoRGB(0.66F * (1.0F - t), 0.85F, 1.0F) & 0xFFFFFF;
			}
		};
	}

	private static int mix(int from, int to, float t) {
		int r = Math.round(Mth.lerp(t, from >> 16 & 255, to >> 16 & 255));
		int g = Math.round(Mth.lerp(t, from >> 8 & 255, to >> 8 & 255));
		int b = Math.round(Mth.lerp(t, from & 255, to & 255));
		return r << 16 | g << 8 | b;
	}

	private static final class Trail {
		final int count;
		final Vector3f[] positions;
		final float[] ages;
		final double[] speeds;
		final double[] travels;
		final int[] colors;
		final float[] alphas;

		Trail(int count) {
			this.count = count;
			this.positions = new Vector3f[count];
			this.ages = new float[count];
			this.speeds = new double[count];
			this.travels = new double[count];
			this.colors = new int[count];
			this.alphas = new float[count];
		}

		void set(int i, Vector3f position, float age, double speed, double travel) {
			this.positions[i] = position;
			this.ages[i] = age;
			this.speeds[i] = speed;
			this.travels[i] = travel;
		}

		void shade(Trails trails, long now, float near) {
			float baseAlpha = trails.opacity.get().floatValue() / 100.0F;
			boolean fade = trails.fade.get();
			for (int i = 0; i < this.count; i++) {
				float age = Mth.clamp(this.ages[i], 0.0F, 1.0F);
				this.alphas[i] = baseAlpha * (fade ? 1.0F - age : 1.0F) * nearFactor(this.positions[i], near);
				this.colors[i] = trails.rgb(i / (float) (this.count - 1), this.speeds[i], now);
			}
		}
	}

	private record Point(Vec3 position, long time, double speed, double travel, long seed) {
	}

	public enum Style {
		RIBBON("Ribbon"),
		LINE("Line"),
		HELIX("Helix"),
		RINGS("Rings"),
		SPARKLES("Sparkles"),
		COMET("Comet");

		private final String label;

		Style(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	public enum ColorMode {
		STATIC("Static"),
		GRADIENT("Gradient"),
		RAINBOW("Rainbow"),
		SPEED("Speed Color");

		private final String label;

		ColorMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return this.label;
		}
	}
}
