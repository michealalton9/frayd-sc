package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class KillEffects extends Module {
	public enum Effect {
		EXPLOSION,
		MIDAS,
		PIANO,
		BEAM,
		KIDNAPAGE,
		FROZEN,
		SHATTER,
		GGS;

		@Override
		public String toString() {
			return switch (this) {
				case EXPLOSION -> "Explosion";
				case MIDAS -> "Midas";
				case PIANO -> "Piano";
				case BEAM -> "Beam";
				case KIDNAPAGE -> "Kidnapage";
				case FROZEN -> "Frozen";
				case SHATTER -> "Shatter";
				case GGS -> "GGs";
			};
		}
	}

	private static final long CREDIT_MILLIS = 5000L;
	private static final int MAX_BURSTS = 8;
	private static final int MAX_STATUES = 8;
	private static final int MAX_PIANOS = 8;
	private static final int MAX_BEAMS = 8;
	private static final int MAX_KIDNAPS = 8;
	private static final int MAX_TOMBS = 8;
	private static final int MAX_SHATTERS = 8;
	private static final int MAX_WORDS = 4;
	private static final long POSE_MILLIS = 500L;
	private static final float EXPLOSION_VOLUME = 4.0F;
	private static final float EXPLOSION_PITCH = 0.6F;
	private static final double TERMINAL_SPEED = 78.4;

	private final EnumSetting<Effect> effect = register(new EnumSetting<>("Effect", Effect.EXPLOSION));
	private final NumberSetting volume = register(new NumberSetting("Volume", 100, 0, 100, 5, "%"));
	private final HeaderSetting explosionHeader = register(new HeaderSetting("Explosion"));
	private final NumberSetting power = register(new NumberSetting("Explosion Power", 1.5, 0.5, 12, 0.25, "x"));
	private final NumberSetting gravity = register(new NumberSetting("Gravity", 2, 0, 4, 0.1, "x"));
	private final HeaderSetting midasHeader = register(new HeaderSetting("Midas"));
	private final NumberSetting fillTime = register(new NumberSetting("Fill Time", 3, 0.5, 10, 0.5, " s"));
	private final HeaderSetting pianoHeader = register(new HeaderSetting("Piano"));
	private final NumberSetting fallSpeed = register(new NumberSetting("Fall Speed", TERMINAL_SPEED, 5, 200, 0.2, " b/s"));

	private final Map<Integer, Long> myHits = new HashMap<>();
	private final Map<Integer, Long> otherHits = new HashMap<>();
	private final Set<Integer> exploded = new HashSet<>();
	private final Map<Integer, AvatarRenderState> poses = new HashMap<>();
	private final Map<Integer, HitPose> hitPoses = new HashMap<>();
	private final List<SkinBurst> bursts = new ArrayList<>();
	private final List<GgsWord> words = new ArrayList<>();
	private final List<MidasStatue> statues = new ArrayList<>();
	private final List<PianoDrop> pianos = new ArrayList<>();
	private final List<BeamStrike> beams = new ArrayList<>();
	private final List<GhostKidnap> kidnaps = new ArrayList<>();
	private final List<FrozenTomb> tombs = new ArrayList<>();
	private final List<ShatterBurst> shatters = new ArrayList<>();
	private final Map<Integer, Vec3> motions = new HashMap<>();
	private final Random random = new Random();

	public KillEffects() {
		super("Kill Effects", Category.WORLD, "Plays a client-side effect on players you kill.");
		this.explosionHeader.visibleWhen(this::isExplosion);
		this.power.visibleWhen(this::isExplosion);
		this.gravity.visibleWhen(this::isExplosion);
		this.midasHeader.visibleWhen(() -> this.effect.get() == Effect.MIDAS);
		this.fillTime.visibleWhen(() -> this.effect.get() == Effect.MIDAS);
		this.pianoHeader.visibleWhen(() -> this.effect.get() == Effect.PIANO);
		this.fallSpeed.visibleWhen(() -> this.effect.get() == Effect.PIANO);
		this.fallSpeed.displayAs(speed -> Math.abs(speed - TERMINAL_SPEED) < 0.05 ? "Terminal" : String.format("%.1f b/s", speed));
	}

	private boolean isExplosion() {
		return this.effect.get() == Effect.EXPLOSION;
	}

	@Override
	protected void onDisable() {
		reset();
	}

	public void reset() {
		this.myHits.clear();
		this.otherHits.clear();
		this.exploded.clear();
		this.poses.clear();
		this.hitPoses.clear();
		this.motions.clear();
		this.bursts.clear();
		this.words.clear();
		clearStatues();
		clearPianos();
		SkinPixels.clearCache();
	}

	public void onDamage(ClientboundDamageEventPacket packet) {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		Entity target = mc.level.getEntity(packet.entityId());
		if (!(target instanceof Player) || target == mc.player) {
			return;
		}
		Entity cause = packet.getSource(mc.level).getEntity();
		if (cause == mc.player) {
			this.myHits.put(target.getId(), System.currentTimeMillis());
			AvatarRenderState pose = this.poses.get(target.getId());
			if (pose != null) {
				this.hitPoses.put(target.getId(), new HitPose(pose, System.currentTimeMillis()));
			}
		} else if (cause instanceof Player) {
			this.otherHits.put(target.getId(), System.currentTimeMillis());
		}
	}

	public void tick(Minecraft mc) {
		if (!isEnabled()) {
			return;
		}
		if (mc.level == null || mc.player == null) {
			this.bursts.clear();
			this.words.clear();
			clearStatues();
			clearPianos();
			return;
		}
		for (AbstractClientPlayer player : mc.level.players()) {
			killed(mc, player);
		}
		for (AbstractClientPlayer player : mc.level.players()) {
			if (player != mc.player && !player.isDeadOrDying()) {
				this.motions.put(player.getId(), player.position().subtract(player.xo, player.yo, player.zo));
			}
		}
		this.exploded.removeIf(id -> !(mc.level.getEntity(id) instanceof Player player) || !player.isDeadOrDying());
		long now = System.currentTimeMillis();
		this.myHits.values().removeIf(time -> now - time > CREDIT_MILLIS);
		this.otherHits.values().removeIf(time -> now - time > CREDIT_MILLIS);
		this.hitPoses.values().removeIf(hit -> now - hit.millis() > CREDIT_MILLIS);
		this.poses.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof AbstractClientPlayer player) || player.isDeadOrDying());
		this.motions.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof AbstractClientPlayer player) || player.isDeadOrDying());
		this.bursts.removeIf(burst -> !burst.tick(mc.level, mc.player));
		this.words.removeIf(word -> !word.tick(mc.level, mc.player));
		this.statues.removeIf(statue -> !statue.tick(mc, mc.level, mc.player));
		this.pianos.removeIf(piano -> !piano.tick(mc, mc.level));
		this.beams.removeIf(beam -> !beam.tick(mc, mc.level));
		this.kidnaps.removeIf(kidnap -> !kidnap.tick(mc.level));
		this.tombs.removeIf(tomb -> !tomb.tick(mc, mc.level));
		this.shatters.removeIf(shatter -> !shatter.tick(mc, mc.level));
	}

	public static void poseModel(Object model, Object state) {
		Ragdoll.pose(model, state);
	}

	public void beforeEntities(Minecraft mc, PoseStack poseStack, LevelRenderState levelState, SubmitNodeCollector collector) {
		if (!isEnabled() || mc.level == null || mc.player == null) {
			return;
		}
		levelState.entityRenderStates.removeIf(state -> state instanceof AvatarRenderState avatar
				&& mc.level.getEntity(avatar.id) instanceof AbstractClientPlayer player && killed(mc, player));
		for (EntityRenderState state : levelState.entityRenderStates) {
			if (state instanceof AvatarRenderState avatar && mc.level.getEntity(avatar.id) instanceof AbstractClientPlayer player
					&& player != mc.player && !player.isDeadOrDying()) {
				this.poses.put(avatar.id, avatar);
			}
		}
		for (MidasStatue statue : this.statues) {
			statue.submit(mc, poseStack, levelState.cameraRenderState, collector);
		}
		for (PianoDrop piano : this.pianos) {
			piano.submit(mc, poseStack, levelState.cameraRenderState, collector);
		}
		for (BeamStrike beam : this.beams) {
			beam.submit(mc, poseStack, levelState.cameraRenderState, collector);
		}
		for (GhostKidnap kidnap : this.kidnaps) {
			kidnap.submit(mc, poseStack, levelState.cameraRenderState, collector);
		}
		for (FrozenTomb tomb : this.tombs) {
			tomb.submit(mc, poseStack, levelState.cameraRenderState, collector);
		}
		for (ShatterBurst shatter : this.shatters) {
			shatter.submit(mc, poseStack, levelState.cameraRenderState, collector);
		}
	}

	private void clearStatues() {
		Minecraft mc = Minecraft.getInstance();
		for (MidasStatue statue : this.statues) {
			statue.stopSound(mc);
		}
		this.statues.clear();
	}

	private void clearPianos() {
		for (PianoDrop piano : this.pianos) {
			piano.stop();
		}
		this.pianos.clear();
		for (BeamStrike beam : this.beams) {
			beam.stop();
		}
		this.beams.clear();
		this.kidnaps.clear();
		this.tombs.clear();
		this.shatters.clear();
		Ragdoll.clear();
	}

	public void render(Minecraft mc) {
		if (!isEnabled() || (this.bursts.isEmpty() && this.beams.isEmpty() && this.tombs.isEmpty() && this.words.isEmpty())) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PoseStack.Pose pose = WorldBuffers.pose();
		if (!this.bursts.isEmpty() || !this.words.isEmpty()) {
			VertexConsumer quads = WorldBuffers.get().getBuffer(WorldRenderTypes.QUADS);
			for (SkinBurst burst : this.bursts) {
				burst.render(quads, pose, camera, partialTick);
			}
			for (GgsWord word : this.words) {
				word.render(quads, pose, camera, partialTick);
			}
		}
		Quaternionf view = mc.gameRenderer.getMainCamera().rotation();
		for (BeamStrike beam : this.beams) {
			beam.render(WorldBuffers.get(), camera, view, partialTick);
		}
		for (FrozenTomb tomb : this.tombs) {
			tomb.render(WorldBuffers.get(), camera, view, partialTick);
		}
	}

	private boolean killed(Minecraft mc, AbstractClientPlayer player) {
		if (player == mc.player || !player.isDeadOrDying()) {
			return false;
		}
		int id = player.getId();
		if (this.exploded.contains(id)) {
			return true;
		}
		if (!credited(id)) {
			return false;
		}
		this.exploded.add(id);
		play(mc, player);
		return true;
	}

	private boolean credited(int id) {
		Long mine = this.myHits.get(id);
		if (mine == null || System.currentTimeMillis() - mine > CREDIT_MILLIS) {
			return false;
		}
		Long other = this.otherHits.get(id);
		return other == null || other <= mine;
	}

	private void play(Minecraft mc, AbstractClientPlayer player) {
		switch (this.effect.get()) {
			case EXPLOSION -> explode(mc, player);
			case MIDAS -> {
				this.statues.add(new MidasStatue(mc, player, frozenPose(player.getId()), (int) Math.round(this.fillTime.get() * 20.0), (float) (this.volume.get() / 100.0)));
				if (this.statues.size() > MAX_STATUES) {
					this.statues.remove(0).stopSound(mc);
				}
			}
			case PIANO -> dropPiano(mc, player);
			case BEAM -> strike(mc, player);
			case KIDNAPAGE -> kidnap(mc, player);
			case FROZEN -> freeze(mc, player);
			case SHATTER -> shatter(mc, player);
			case GGS -> {
				this.words.add(new GgsWord(mc.level, player.position(), SkinPixels.of(mc, player), mc.player, (float) (this.volume.get() / 100.0), this.random));
				if (this.words.size() > MAX_WORDS) {
					this.words.remove(0);
				}
			}
		}
	}

	private void shatter(Minecraft mc, AbstractClientPlayer player) {
		EntityRenderState pose = frozenPose(player.getId());
		if (pose == null) {
			pose = mc.getEntityRenderDispatcher().extractEntity(player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
		if (!(pose instanceof AvatarRenderState avatar)) {
			return;
		}
		this.shatters.add(new ShatterBurst(mc, avatar, new Vec3(avatar.x, avatar.y, avatar.z), player.getBbHeight(),
				(float) (this.volume.get() / 100.0), this.random));
		if (this.shatters.size() > MAX_SHATTERS) {
			this.shatters.remove(0);
		}
	}

	private void freeze(Minecraft mc, AbstractClientPlayer player) {
		EntityRenderState pose = frozenPose(player.getId());
		if (pose == null) {
			pose = mc.getEntityRenderDispatcher().extractEntity(player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
		if (!(pose instanceof AvatarRenderState avatar)) {
			return;
		}
		this.tombs.add(new FrozenTomb(mc, avatar, new Vec3(avatar.x, avatar.y, avatar.z), player.getBbHeight(),
				(float) (this.volume.get() / 100.0), this.random));
		if (this.tombs.size() > MAX_TOMBS) {
			this.tombs.remove(0);
		}
	}

	private void kidnap(Minecraft mc, AbstractClientPlayer player) {
		EntityRenderState pose = frozenPose(player.getId());
		if (pose == null) {
			pose = mc.getEntityRenderDispatcher().extractEntity(player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
		if (!(pose instanceof AvatarRenderState avatar)) {
			return;
		}
		this.kidnaps.add(new GhostKidnap(mc, avatar, new Vec3(avatar.x, avatar.y, avatar.z), player.getBbHeight()));
		if (this.kidnaps.size() > MAX_KIDNAPS) {
			this.kidnaps.remove(0);
		}
	}

	private void strike(Minecraft mc, AbstractClientPlayer player) {
		Vec3 motion = this.motions.remove(player.getId());
		if (motion == null) {
			motion = player.position().subtract(player.xo, player.yo, player.zo);
		}
		EntityRenderState pose = frozenPose(player.getId());
		if (pose == null) {
			pose = mc.getEntityRenderDispatcher().extractEntity(player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
		if (!(pose instanceof AvatarRenderState avatar)) {
			return;
		}
		Vec3 origin = new Vec3(avatar.x, avatar.y, avatar.z);
		this.beams.add(new BeamStrike(mc, avatar, origin, motion, player.getBbHeight(), (float) (this.volume.get() / 100.0), this.random));
		if (this.beams.size() > MAX_BEAMS) {
			this.beams.remove(0).stop();
		}
	}

	private void dropPiano(Minecraft mc, AbstractClientPlayer player) {
		EntityRenderState pose = frozenPose(player.getId());
		if (pose == null) {
			pose = mc.getEntityRenderDispatcher().extractEntity(player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		}
		if (!(pose instanceof AvatarRenderState avatar)) {
			return;
		}
		Vec3 origin = new Vec3(avatar.x, avatar.y, avatar.z);
		this.pianos.add(new PianoDrop(mc, avatar, origin, player.getBbHeight(), (float) (this.volume.get() / 100.0),
				this.fallSpeed.get() / 20.0, this.random));
		if (this.pianos.size() > MAX_PIANOS) {
			this.pianos.remove(0).stop();
		}
	}

	private AvatarRenderState frozenPose(int id) {
		HitPose hit = this.hitPoses.remove(id);
		if (hit != null && System.currentTimeMillis() - hit.millis() <= POSE_MILLIS) {
			return hit.pose();
		}
		return this.poses.remove(id);
	}

	private void explode(Minecraft mc, AbstractClientPlayer player) {
		Vec3 feet = player.position();
		SkinPixels.Pixels pixels = SkinPixels.of(mc, player);
		this.bursts.add(new SkinBurst(mc.level, feet, pixels, this.power.get(), this.gravity.get(), this.random));
		if (this.bursts.size() > MAX_BURSTS) {
			this.bursts.remove(0);
		}
		float loudness = (float) (this.volume.get() / 100.0);
		if (loudness > 0.0F) {
			mc.level.playLocalSound(feet.x, feet.y + 1.0, feet.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS,
					EXPLOSION_VOLUME * loudness, EXPLOSION_PITCH, false);
		}
	}

	private record HitPose(AvatarRenderState pose, long millis) {
	}
}
