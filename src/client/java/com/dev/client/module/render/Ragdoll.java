package com.dev.client.module.render;

import com.dev.client.hook.Access;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class Ragdoll {
	private static final Map<Object, Ragdoll> ACTIVE = new IdentityHashMap<>();
	private static final float UNIT = 1.0F / 16.0F;
	private static final float MODEL_OFFSET = -1.501F;
	private static final double GRAVITY = 0.08;
	private static final double DRAG = 0.98;
	private static final double FRICTION = 0.6;
	private static final double RADIUS = 0.08;
	private static final int ITERATIONS = 8;
	private static final float[][] POINTS = {
			{0, 0, 0, 0}, {0, 4, 0, 0}, {0, -4, 0, 0}, {0, 4, 12, 0}, {0, -4, 12, 0}, {0, 0, 6, -2}, {0, 0, 6, 2},
			{1, 0, 0, 0}, {1, 0, -8, 0}, {1, 0, -4, -4},
			{2, 0, 0, 0}, {2, -1, 10, 0}, {2, -1, 5, -2},
			{3, 0, 0, 0}, {3, 1, 10, 0}, {3, 1, 5, -2},
			{4, 0, 0, 0}, {4, 0, 10.5F, 0}, {4, 0, 6, -2},
			{5, 0, 0, 0}, {5, 0, 10.5F, 0}, {5, 0, 6, -2}};
	private static final int[][] FRAMES = {{0, 3, 5}, {7, 8, 9}, {10, 11, 12}, {13, 14, 15}, {16, 17, 18}, {19, 20, 21}};
	private static final int[] RIGID = {0, 1, 2, 3, 4, 5, 6, 7, 10, 13, 16, 19};
	private static final int[][] LIMITS = {{8, 3}, {8, 4}, {17, 0}, {20, 0}};
	private static final float LIMIT_RATIO = 0.78F;
	private static final int[][] CLEARANCE = {{11, 5}, {11, 6}, {14, 5}, {14, 6}, {17, 20}};
	private static final float CLEARANCE_PIXELS = 3.5F;

	private final Object state;
	private final Vec3 origin;
	private final Vector3f[] position = new Vector3f[POINTS.length];
	private final Vector3f[] previous = new Vector3f[POINTS.length];
	private final Vector3f[] last = new Vector3f[POINTS.length];
	private final List<Link> links = new ArrayList<>();
	private final Matrix4f toModel;
	private final Quaternionf rootRotation;
	private final Quaternionf[] startRotation = new Quaternionf[FRAMES.length];
	private final Matrix3f[] startFrame = new Matrix3f[FRAMES.length];
	private boolean started;

	private Ragdoll(Object state, Vec3 origin, Matrix4f root, Vector3f[] points, Quaternionf[] partRotations, float scale) {
		this.state = state;
		this.origin = origin;
		this.toModel = new Matrix4f(root).invert();
		this.rootRotation = root.getNormalizedRotation(new Quaternionf());
		for (int i = 0; i < points.length; i++) {
			this.position[i] = new Vector3f(points[i]);
			this.previous[i] = new Vector3f(points[i]);
			this.last[i] = new Vector3f(points[i]);
		}
		for (int part = 0; part < FRAMES.length; part++) {
			this.startRotation[part] = new Quaternionf(this.rootRotation).mul(partRotations[part]);
			this.startFrame[part] = frame(FRAMES[part], this.position);
		}
		for (int i = 0; i < RIGID.length; i++) {
			for (int j = i + 1; j < RIGID.length; j++) {
				rigid(RIGID[i], RIGID[j]);
			}
		}
		for (int part = 1; part < FRAMES.length; part++) {
			int[] f = FRAMES[part];
			rigid(f[0], f[1]);
			rigid(f[0], f[2]);
			rigid(f[1], f[2]);
		}
		for (int[] limit : LIMITS) {
			this.links.add(new Link(limit[0], limit[1], distance(limit[0], limit[1]) * LIMIT_RATIO, false));
		}
		for (int[] clearance : CLEARANCE) {
			this.links.add(new Link(clearance[0], clearance[1], CLEARANCE_PIXELS * UNIT * scale, false));
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	static Ragdoll create(Minecraft mc, LivingEntityRenderState state, Vec3 origin) {
		if (!(mc.getEntityRenderDispatcher().getRenderer(state) instanceof LivingEntityRenderer renderer)
				|| !(renderer.getModel() instanceof HumanoidModel<?> model)) {
			return null;
		}
		try {
			((EntityModel) model).setupAnim(state);
			PoseStack poseStack = new PoseStack();
			Vec3 offset = renderer.getRenderOffset(state);
			poseStack.translate(offset.x, offset.y, offset.z);
			poseStack.scale(state.scale, state.scale, state.scale);
			Access.setupRotations(renderer, state, poseStack, state.bodyRot, state.scale);
			poseStack.scale(-1.0F, -1.0F, 1.0F);
			Access.rendererScale(renderer, state, poseStack);
			poseStack.translate(0.0F, MODEL_OFFSET, 0.0F);
			model.root().translateAndRotate(poseStack);
			Matrix4f root = new Matrix4f(poseStack.last().pose());
			ModelPart[] parts = parts(model);
			Quaternionf[] rotations = new Quaternionf[parts.length];
			Matrix4f[] transforms = new Matrix4f[parts.length];
			for (int i = 0; i < parts.length; i++) {
				poseStack.pushPose();
				parts[i].translateAndRotate(poseStack);
				transforms[i] = new Matrix4f(poseStack.last().pose());
				poseStack.popPose();
				rotations[i] = new Quaternionf().rotationZYX(parts[i].zRot, parts[i].yRot, parts[i].xRot);
			}
			Vector3f[] points = new Vector3f[POINTS.length];
			for (int i = 0; i < POINTS.length; i++) {
				float[] point = POINTS[i];
				points[i] = transforms[(int) point[0]].transformPosition(point[1] * UNIT, point[2] * UNIT, point[3] * UNIT, new Vector3f());
			}
			float scale = root.getScale(new Vector3f()).x;
			return new Ragdoll(state, origin, root, points, rotations, scale);
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static ModelPart[] parts(HumanoidModel<?> model) {
		return new ModelPart[]{model.body, model.head, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
	}

	static void pose(Object model, Object state) {
		if (ACTIVE.isEmpty() || !(model instanceof HumanoidModel<?> humanoid)) {
			return;
		}
		Ragdoll ragdoll = ACTIVE.get(state);
		if (ragdoll != null) {
			ragdoll.apply(humanoid, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
	}

	static void clear() {
		ACTIVE.clear();
	}

	Vec3 torso() {
		Vector3f front = this.position[5];
		Vector3f back = this.position[6];
		return this.origin.add((front.x + back.x) / 2.0, (front.y + back.y) / 2.0, (front.z + back.z) / 2.0);
	}

	Vec3 center() {
		return this.origin.add(this.position[0].x, this.position[0].y, this.position[0].z);
	}

	Vec3 torso(float partialTick) {
		Vector3f front = new Vector3f(this.last[5]).lerp(this.position[5], partialTick);
		Vector3f back = new Vector3f(this.last[6]).lerp(this.position[6], partialTick);
		return this.origin.add((front.x + back.x) / 2.0, (front.y + back.y) / 2.0, (front.z + back.z) / 2.0);
	}

	void start(Random random) {
		kick(random, Vec3.ZERO, random.nextDouble() * Math.PI * 2.0, 0.18, 0.3, 0.4);
	}

	void launch(Vec3 motion, Vec3 direction, Random random) {
		double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
		double angle = horizontal > 0.15 ? Math.atan2(direction.z, direction.x) : random.nextDouble() * Math.PI * 2.0;
		Vec3 base = new Vec3(motion.x, Math.clamp(motion.y, -1.0, 0.5), motion.z).add(direction.scale(0.2));
		kick(random, base, angle, 0.2, 0.05, 0.25);
	}

	void push(Vec3 force) {
		if (!this.started) {
			return;
		}
		for (Vector3f point : this.previous) {
			point.sub((float) force.x, (float) force.y, (float) force.z);
		}
	}

	private void kick(Random random, Vec3 base, double angle, double sideways, double down, double downPerHeight) {
		this.started = true;
		ACTIVE.put(this.state, this);
		double pushX = Math.cos(angle);
		double pushZ = Math.sin(angle);
		float height = Math.max(0.5F, this.position[8].y);
		for (int i = 0; i < POINTS.length; i++) {
			float h = Math.clamp(this.position[i].y / height, 0.0F, 1.0F);
			Vector3f velocity = new Vector3f(
					(float) (base.x + pushX * sideways * h + (random.nextDouble() - 0.5) * 0.04),
					(float) (base.y - down - downPerHeight * h),
					(float) (base.z + pushZ * sideways * h + (random.nextDouble() - 0.5) * 0.04));
			this.position[i].sub(velocity, this.previous[i]);
		}
	}

	void stop() {
		ACTIVE.remove(this.state);
	}

	void tick(ClientLevel level) {
		if (!this.started) {
			return;
		}
		Vector3f[] settled = new Vector3f[POINTS.length];
		for (int i = 0; i < POINTS.length; i++) {
			this.last[i].set(this.position[i]);
			Vector3f velocity = new Vector3f(this.position[i]).sub(this.previous[i]).mul((float) DRAG);
			velocity.y -= (float) GRAVITY;
			this.previous[i].set(this.position[i]);
			Vec3 wanted = new Vec3(velocity.x, velocity.y, velocity.z);
			Vec3 allowed = collide(level, this.position[i], wanted);
			this.position[i].add((float) allowed.x, (float) allowed.y, (float) allowed.z);
			double vx = allowed.x;
			double vy = allowed.y;
			double vz = allowed.z;
			if (allowed.y != wanted.y && wanted.y < 0.0) {
				vx *= FRICTION;
				vz *= FRICTION;
				vy = 0.0;
			}
			this.position[i].sub((float) vx, (float) vy, (float) vz, this.previous[i]);
			settled[i] = new Vector3f(this.position[i]);
		}
		for (int iteration = 0; iteration < ITERATIONS; iteration++) {
			for (Link link : this.links) {
				link.solve(this.position);
			}
		}
		for (int i = 0; i < POINTS.length; i++) {
			Vector3f moved = new Vector3f(this.position[i]).sub(settled[i]);
			Vec3 wanted = new Vec3(moved.x, moved.y, moved.z);
			Vec3 allowed = collide(level, settled[i], wanted);
			this.position[i].set(settled[i]).add((float) allowed.x, (float) allowed.y, (float) allowed.z);
			if (allowed.x != wanted.x) {
				this.previous[i].x = this.position[i].x;
			}
			if (allowed.y != wanted.y) {
				this.previous[i].y = this.position[i].y;
			}
			if (allowed.z != wanted.z) {
				this.previous[i].z = this.position[i].z;
			}
		}
	}

	private Vec3 collide(ClientLevel level, Vector3f point, Vec3 movement) {
		if (movement.lengthSqr() < 1.0E-10) {
			return movement;
		}
		double x = this.origin.x + point.x;
		double y = this.origin.y + point.y;
		double z = this.origin.z + point.z;
		AABB box = new AABB(x - RADIUS, y - RADIUS, z - RADIUS, x + RADIUS, y + RADIUS, z + RADIUS);
		return Entity.collideBoundingBox(null, movement, box, level, List.of());
	}

	private void apply(HumanoidModel<?> model, float partialTick) {
		Vector3f[] points = new Vector3f[POINTS.length];
		for (int i = 0; i < POINTS.length; i++) {
			points[i] = new Vector3f(this.last[i]).lerp(this.position[i], partialTick);
		}
		ModelPart[] parts = parts(model);
		Quaternionf toLocal = new Quaternionf(this.rootRotation).conjugate();
		Vector3f euler = new Vector3f();
		Vector3f pivot = new Vector3f();
		for (int part = 0; part < FRAMES.length; part++) {
			Matrix3f delta = frame(FRAMES[part], points).mul(new Matrix3f(this.startFrame[part]).transpose());
			Quaternionf world = new Quaternionf().setFromNormalized(delta).mul(this.startRotation[part]);
			Quaternionf local = new Quaternionf(toLocal).mul(world);
			local.getEulerAnglesZYX(euler);
			this.toModel.transformPosition(points[FRAMES[part][0]], pivot);
			ModelPart target = parts[part];
			target.x = pivot.x * 16.0F;
			target.y = pivot.y * 16.0F;
			target.z = pivot.z * 16.0F;
			target.xRot = euler.x;
			target.yRot = euler.y;
			target.zRot = euler.z;
		}
	}

	private static Matrix3f frame(int[] indices, Vector3f[] points) {
		Vector3f a = new Vector3f(points[indices[1]]).sub(points[indices[0]]).normalize();
		Vector3f b = new Vector3f(points[indices[2]]).sub(points[indices[0]]);
		b.sub(new Vector3f(a).mul(b.dot(a))).normalize();
		Vector3f c = new Vector3f(a).cross(b);
		return new Matrix3f(a, b, c);
	}

	private void rigid(int a, int b) {
		this.links.add(new Link(a, b, distance(a, b), true));
	}

	private float distance(int a, int b) {
		return this.position[a].distance(this.position[b]);
	}

	private record Link(int a, int b, float length, boolean exact) {
		void solve(Vector3f[] points) {
			Vector3f pa = points[this.a];
			Vector3f pb = points[this.b];
			float dx = pb.x - pa.x;
			float dy = pb.y - pa.y;
			float dz = pb.z - pa.z;
			float current = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (current < 1.0E-6F || (!this.exact && current >= this.length)) {
				return;
			}
			float push = (current - this.length) / current * 0.5F;
			pa.add(dx * push, dy * push, dz * push);
			pb.sub(dx * push, dy * push, dz * push);
		}
	}
}
