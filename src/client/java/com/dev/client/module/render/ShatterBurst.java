package com.dev.client.module.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class ShatterBurst {
	private static final int LIFETIME = 120;
	private static final int FADE_TICKS = 20;
	private static final double SHARD_RANGE = 96.0;
	private static final float CUT_MIN = 0.38F;
	private static final float CUT_RANGE = 0.24F;
	private static final BodyShatter.Launch LAUNCH = new BodyShatter.Launch(0.12, 0.18, 0.12, 0.2);
	private static final Map<String, boolean[]> SPLITS = Map.of(
			"head", new boolean[]{true, true, false},
			"body", new boolean[]{true, true, false},
			"right_arm", new boolean[]{false, true, false},
			"left_arm", new boolean[]{false, true, false},
			"right_leg", new boolean[]{false, true, false},
			"left_leg", new boolean[]{false, true, false});

	private final ClientLevel level;
	private final Identifier skin;
	private final List<FrostShard> pieces;
	private int age;

	ShatterBurst(Minecraft mc, AvatarRenderState frozen, Vec3 origin, float top, float volume, Random random) {
		this.level = mc.level;
		this.skin = frozen.skin == null ? null : frozen.skin.body().texturePath();
		Vec3 centre = origin.add(0.0, top * 0.5, 0.0);
		Map<String, float[][]> cuts = new HashMap<>();
		this.pieces = BodyShatter.build(mc, frozen, origin, centre, random,
				(part, size) -> cuts.computeIfAbsent(part, name -> cutsFor(name, random)), true, LAUNCH);
		if (volume > 0.0F) {
			this.level.playLocalSound(centre.x, centre.y, centre.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5F * volume, 0.9F, false);
		}
	}

	private static float[][] cutsFor(String part, Random random) {
		boolean[] split = SPLITS.getOrDefault(part, new boolean[3]);
		float[][] cuts = new float[3][];
		for (int axis = 0; axis < 3; axis++) {
			cuts[axis] = split[axis] ? new float[]{0.0F, CUT_MIN + random.nextFloat() * CUT_RANGE, 1.0F} : new float[]{0.0F, 1.0F};
		}
		return cuts;
	}

	boolean tick(Minecraft mc, ClientLevel current) {
		if (current != this.level) {
			return false;
		}
		this.age++;
		Vec3 eyes = mc.player == null ? Vec3.ZERO : mc.player.getEyePosition();
		for (FrostShard piece : this.pieces) {
			piece.tick(this.level);
		}
		this.pieces.removeIf(piece -> piece.tooFar(eyes, SHARD_RANGE));
		return this.age < LIFETIME && !this.pieces.isEmpty();
	}

	void submit(Minecraft mc, PoseStack poseStack, CameraRenderState camera, SubmitNodeCollector collector) {
		if (this.skin == null || this.pieces.isEmpty()) {
			return;
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float alpha = Mth.clamp((LIFETIME - this.age - partialTick) / FADE_TICKS, 0.0F, 1.0F);
		if (alpha <= 0.0F) {
			return;
		}
		int color = Math.round(alpha * 255.0F) << 24 | 0xFFFFFF;
		Vec3 cameraPos = camera.pos;
		collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(this.skin), (pose, consumer) -> {
			for (FrostShard piece : this.pieces) {
				piece.renderSkin(consumer, pose, cameraPos, partialTick, color);
			}
		});
	}
}
