package com.dev.client.module.render;

import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

public class KillEffects extends Module {
	public enum Effect {
		EXPLOSION,
		MIDAS,
		PIANO,
		BEAM,
		KIDNAPAGE,
		FROZEN,
		SHATTER,
		GGS,
		EXPIRATION_DATE,
		RANDOM;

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
				case EXPIRATION_DATE -> "Expiration Date";
				case RANDOM -> "Random";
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
	private static final int MAX_EXPIRATIONS = 8;
	private static final long SWING_MILLIS = 1000L;
	private static final double PROJECTILE_SPEED_SCALE = 0.25;
	private static final double REACH_RAY = 10.0;
	private static final long ALT_KILL_MILLIS = 1500L;
	private static final long SPECTATOR_KILL_MILLIS = 3000L;
	private static final long REMOVED_KILL_MILLIS = 1000L;
	private static final double TELEPORT_DISTANCE = 8.0;
	private static final double NEAR_DISTANCE_SQR = 64.0 * 64.0;
	private static final long HIDE_MILLIS = 1000L;
	private static final double HIDE_RANGE_SQR = 4.0 * 4.0;
	private static final double MOVED_POSE_SQR = 4.0 * 4.0;
	private static final Pattern KILL_WORDS = Pattern.compile(
			"(?i)\\b(killed|kill|slain|eliminated|died|shot|knocked|finished|murdered|destroyed|fell|blown up)\\b|[\u2620\u2694]");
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
	private final List<ExpirationDate> expirations = new ArrayList<>();
	private final Map<Integer, Swing> swings = new HashMap<>();
	private final Map<Integer, Swing> hits = new HashMap<>();
	private final Map<Integer, Tracked> tracked = new HashMap<>();
	private final Map<Integer, Long> chatKills = new HashMap<>();
	private final Map<Integer, Hidden> hidden = new HashMap<>();
	private final List<MidasStatue> statues = new ArrayList<>();
	private final List<PianoDrop> pianos = new ArrayList<>();
	private final List<BeamStrike> beams = new ArrayList<>();
	private final List<GhostKidnap> kidnaps = new ArrayList<>();
	private final List<FrozenTomb> tombs = new ArrayList<>();
	private final List<ShatterBurst> shatters = new ArrayList<>();
	private final Map<Integer, Vec3> motions = new HashMap<>();
	private final Random random = new Random();
	private Effect lastRandom;

	public KillEffects() {
		super("Kill Effects", Category.WORLD, "Plays a client-side effect on players you kill.");
		this.explosionHeader.visibleWhen(this::isExplosion);
		this.power.visibleWhen(this::isExplosion);
		this.gravity.visibleWhen(this::isExplosion);
		this.midasHeader.visibleWhen(() -> shows(Effect.MIDAS));
		this.fillTime.visibleWhen(() -> shows(Effect.MIDAS));
		this.pianoHeader.visibleWhen(() -> shows(Effect.PIANO));
		this.fallSpeed.visibleWhen(() -> shows(Effect.PIANO));
		this.fallSpeed.displayAs(speed -> Math.abs(speed - TERMINAL_SPEED) < 0.05 ? "Terminal" : String.format("%.1f b/s", speed));
	}

	private boolean isExplosion() {
		return shows(Effect.EXPLOSION);
	}

	private boolean shows(Effect wanted) {
		return this.effect.get() == wanted || this.effect.get() == Effect.RANDOM;
	}

	private Effect pick() {
		Effect chosen = this.effect.get();
		if (chosen != Effect.RANDOM) {
			return chosen;
		}
		Effect[] all = Effect.values();
		Effect next;
		do {
			next = all[this.random.nextInt(all.length - 1)];
		} while (next == this.lastRandom && all.length > 2);
		this.lastRandom = next;
		return next;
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
		this.expirations.clear();
		this.swings.clear();
		this.hits.clear();
		this.tracked.clear();
		this.chatKills.clear();
		this.hidden.clear();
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
			this.hits.put(target.getId(), hitSwing(mc, target, packet.getSource(mc.level).getDirectEntity()));
			AvatarRenderState pose = this.poses.get(target.getId());
			if (pose != null) {
				this.hitPoses.put(target.getId(), new HitPose(pose, System.currentTimeMillis()));
			}
		} else if (cause instanceof Player) {
			this.otherHits.put(target.getId(), System.currentTimeMillis());
		}
	}

	public void onAttack(Player attacker, Entity target) {
		if (isEnabled() && target instanceof Player) {
			this.myHits.put(target.getId(), System.currentTimeMillis());
			this.swings.put(target.getId(), swing(target, attacker.getEyePosition(), attacker.getLookAngle(),
					attacker.getDeltaMovement().length(), ExpirationDate.weapon(attacker.getMainHandItem())));
		}
	}

	private Swing hitSwing(Minecraft mc, Entity target, Entity direct) {
		Swing swing = this.swings.get(target.getId());
		long now = System.currentTimeMillis();
		if (swing != null && now - swing.millis() <= SWING_MILLIS) {
			return swing;
		}
		if (direct != null && direct != mc.player) {
			Vec3 motion = direct.getDeltaMovement();
			Vec3 look = motion.lengthSqr() > 1.0E-4 ? motion.normalize() : target.position().subtract(direct.position()).normalize();
			return swing(target, direct.position().subtract(look.scale(2.0)), look, motion.length() * PROJECTILE_SPEED_SCALE,
					ExpirationDate.Weapon.NORMAL);
		}
		return swing(target, mc.player.getEyePosition(), mc.player.getLookAngle(), mc.player.getDeltaMovement().length(),
				ExpirationDate.weapon(mc.player.getMainHandItem()));
	}

	private static Swing swing(Entity target, Vec3 eye, Vec3 look, double speed, ExpirationDate.Weapon weapon) {
		AABB box = target.getBoundingBox();
		Vec3 point = box.clip(eye, eye.add(look.scale(REACH_RAY))).orElse(null);
		if (point == null) {
			double along = Math.max(0.0, box.getCenter().subtract(eye).dot(look));
			Vec3 nearest = eye.add(look.scale(along));
			point = new Vec3(Mth.clamp(nearest.x, box.minX, box.maxX), Mth.clamp(nearest.y, box.minY, box.maxY), Mth.clamp(nearest.z, box.minZ, box.maxZ));
		}
		return new Swing(point.subtract(target.position()), look, speed, weapon, System.currentTimeMillis());
	}

	public void tick(Minecraft mc) {
		if (!isEnabled()) {
			return;
		}
		if (mc.level == null || mc.player == null) {
			this.bursts.clear();
			this.words.clear();
			this.expirations.clear();
			clearStatues();
			clearPianos();
			return;
		}
		for (AbstractClientPlayer player : mc.level.players()) {
			killed(mc, player);
		}
		altKills(mc);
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
		this.swings.values().removeIf(swing -> now - swing.millis() > CREDIT_MILLIS);
		this.hits.values().removeIf(swing -> now - swing.millis() > CREDIT_MILLIS);
		this.poses.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof AbstractClientPlayer player) || player.isDeadOrDying());
		this.motions.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof AbstractClientPlayer player) || player.isDeadOrDying());
		this.bursts.removeIf(burst -> !burst.tick(mc.level, mc.player));
		this.words.removeIf(word -> !word.tick(mc.level, mc.player));
		this.expirations.removeIf(expiration -> !expiration.tick(mc.level, mc.player));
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
				&& mc.level.getEntity(avatar.id) instanceof AbstractClientPlayer player && (killed(mc, player) || hiddenNow(player)));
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
		if (!isEnabled() || (this.bursts.isEmpty() && this.beams.isEmpty() && this.tombs.isEmpty() && this.words.isEmpty()
				&& this.expirations.isEmpty())) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PoseStack.Pose pose = WorldBuffers.pose();
		if (!this.bursts.isEmpty() || !this.words.isEmpty() || !this.expirations.isEmpty()) {
			VertexConsumer quads = WorldBuffers.get().getBuffer(WorldRenderTypes.QUADS);
			for (ExpirationDate expiration : this.expirations) {
				expiration.render(quads, pose, camera, partialTick);
			}
			for (SkinBurst burst : this.bursts) {
				burst.render(quads, pose, camera, partialTick);
			}
			for (GgsWord word : this.words) {
				word.render(quads, pose, camera, partialTick);
			}
		}
		Quaternionf view = mc.gameRenderer.getMainCamera().rotation();
		for (ExpirationDate expiration : this.expirations) {
			expiration.renderGlow(WorldBuffers.get().getBuffer(WorldRenderTypes.RAY_GLOW), view, camera, partialTick);
		}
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
		play(mc, player, player.position());
		return true;
	}

	private void altKills(Minecraft mc) {
		long now = System.currentTimeMillis();
		for (Map.Entry<Integer, Long> hit : List.copyOf(this.myHits.entrySet())) {
			int id = hit.getKey();
			long age = now - hit.getValue();
			if (age > SPECTATOR_KILL_MILLIS || this.exploded.contains(id)) {
				continue;
			}
			Tracked tracked = this.tracked.get(id);
			Entity entity = mc.level.getEntity(id);
			if (entity instanceof AbstractClientPlayer player && !player.isRemoved() && !player.isDeadOrDying()) {
				if (tracked == null) {
					this.tracked.put(id, new Tracked(player, player.position(), player.isSpectator(), player.isInvisible()));
					continue;
				}
				Long chat = this.chatKills.get(id);
				PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player.getUUID());
				boolean listedSpectator = info != null && info.getGameMode() == GameType.SPECTATOR;
				boolean quick = age <= ALT_KILL_MILLIS;
				boolean signal = listedSpectator
						|| chat != null && now - chat <= ALT_KILL_MILLIS
						|| quick && !tracked.spectator() && player.isSpectator()
						|| quick && !tracked.invisible() && player.isInvisible()
						|| quick && player.position().distanceTo(tracked.last()) > TELEPORT_DISTANCE;
				if (signal && credited(id)) {
					altKill(mc, player, tracked.last());
				} else {
					this.tracked.put(id, new Tracked(player, player.position(), tracked.spectator() || player.isSpectator(),
							tracked.invisible() || player.isInvisible()));
				}
			} else if (tracked != null && !(entity instanceof AbstractClientPlayer dead && dead.isDeadOrDying())) {
				if (age <= REMOVED_KILL_MILLIS && tracked.last().distanceToSqr(mc.player.position()) <= NEAR_DISTANCE_SQR && credited(id)) {
					altKill(mc, tracked.player(), tracked.last());
				}
				this.tracked.remove(id);
			}
		}
		this.tracked.keySet().removeIf(id -> {
			Long time = this.myHits.get(id);
			return time == null || now - time > SPECTATOR_KILL_MILLIS;
		});
		this.chatKills.values().removeIf(time -> now - time > ALT_KILL_MILLIS);
		this.hidden.values().removeIf(hide -> now - hide.millis() > HIDE_MILLIS);
	}

	private void altKill(Minecraft mc, AbstractClientPlayer player, Vec3 feet) {
		int id = player.getId();
		this.myHits.remove(id);
		this.tracked.remove(id);
		this.chatKills.remove(id);
		this.hidden.put(id, new Hidden(feet, System.currentTimeMillis()));
		moveTo(this.poses.get(id), feet);
		HitPose hit = this.hitPoses.get(id);
		if (hit != null) {
			moveTo(hit.pose(), feet);
		}
		play(mc, player, feet);
	}

	private static void moveTo(AvatarRenderState pose, Vec3 feet) {
		if (pose != null && feet.distanceToSqr(pose.x, pose.y, pose.z) > MOVED_POSE_SQR) {
			pose.x = feet.x;
			pose.y = feet.y;
			pose.z = feet.z;
		}
	}

	private boolean hiddenNow(AbstractClientPlayer player) {
		Hidden hide = this.hidden.get(player.getId());
		return hide != null && System.currentTimeMillis() - hide.millis() <= HIDE_MILLIS
				&& player.position().distanceToSqr(hide.feet()) <= HIDE_RANGE_SQR;
	}

	public void onGameMessage(Component message) {
		Minecraft mc = Minecraft.getInstance();
		if (!isEnabled() || mc.level == null || mc.player == null || this.myHits.isEmpty()) {
			return;
		}
		String text = message.getString();
		if (message.getContents() instanceof TranslatableContents translatable && translatable.getKey().startsWith("death.")
				&& translatable.getArgs().length > 0) {
			text = translatable.getArgs()[0] instanceof Component victim ? victim.getString() : String.valueOf(translatable.getArgs()[0]);
		} else if (!containsWord(text, mc.player.getGameProfile().name()) && !KILL_WORDS.matcher(text).find()) {
			return;
		}
		long now = System.currentTimeMillis();
		for (Map.Entry<Integer, Long> hit : this.myHits.entrySet()) {
			if (now - hit.getValue() > ALT_KILL_MILLIS) {
				continue;
			}
			Tracked tracked = this.tracked.get(hit.getKey());
			Entity entity = mc.level.getEntity(hit.getKey());
			Player victim = entity instanceof Player player ? player : tracked != null ? tracked.player() : null;
			if (victim != null && containsWord(text, victim.getGameProfile().name())) {
				this.chatKills.put(hit.getKey(), now);
			}
		}
	}

	private static boolean containsWord(String text, String word) {
		return Pattern.compile("(?i)(?<![A-Za-z0-9_])" + Pattern.quote(word) + "(?![A-Za-z0-9_])").matcher(text).find();
	}

	private boolean credited(int id) {
		Long mine = this.myHits.get(id);
		if (mine == null || System.currentTimeMillis() - mine > CREDIT_MILLIS) {
			return false;
		}
		Long other = this.otherHits.get(id);
		return other == null || other <= mine;
	}

	private void play(Minecraft mc, AbstractClientPlayer player, Vec3 feet) {
		switch (pick()) {
			case EXPLOSION -> explode(mc, player, feet);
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
			case EXPIRATION_DATE -> expire(mc, player, feet);
			case GGS -> {
				this.words.add(new GgsWord(mc.level, feet, SkinPixels.of(mc, player), mc.player, (float) (this.volume.get() / 100.0), this.random));
				if (this.words.size() > MAX_WORDS) {
					this.words.remove(0);
				}
			}
			case RANDOM -> {
			}
		}
	}

	private void expire(Minecraft mc, AbstractClientPlayer player, Vec3 feet) {
		Swing swing = this.hits.remove(player.getId());
		if (swing == null) {
			swing = this.swings.remove(player.getId());
		}
		ExpirationDate.Hit hit;
		if (swing != null) {
			Vec3 impact = new Vec3(swing.impact().x, Mth.clamp(swing.impact().y, 0.0, player.getBbHeight()), swing.impact().z);
			hit = new ExpirationDate.Hit(impact, swing.direction(), swing.speed(), swing.weapon());
		} else {
			Vec3 toward = feet.subtract(mc.player.position());
			hit = new ExpirationDate.Hit(new Vec3(0.0, player.getBbHeight() * 0.65, 0.0), new Vec3(toward.x, 0.0, toward.z),
					mc.player.getDeltaMovement().length(), ExpirationDate.weapon(mc.player.getMainHandItem()));
		}
		this.expirations.add(new ExpirationDate(mc.level, feet, SkinPixels.of(mc, player), hit, this.random));
		if (this.expirations.size() > MAX_EXPIRATIONS) {
			this.expirations.remove(0);
		}
		float loudness = (float) (this.volume.get() / 100.0);
		if (loudness > 0.0F) {
			Vec3 at = feet.add(hit.impact());
			mc.level.playLocalSound(at.x, at.y, at.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, loudness, 1.5F, false);
			mc.level.playLocalSound(at.x, at.y, at.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, loudness,
					hit.weapon() == ExpirationDate.Weapon.MACE ? 0.5F : 0.8F, false);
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

	private void explode(Minecraft mc, AbstractClientPlayer player, Vec3 feet) {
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

	private record Tracked(AbstractClientPlayer player, Vec3 last, boolean spectator, boolean invisible) {
	}

	private record Hidden(Vec3 feet, long millis) {
	}

	private record Swing(Vec3 impact, Vec3 direction, double speed, ExpirationDate.Weapon weapon, long millis) {
	}
}
