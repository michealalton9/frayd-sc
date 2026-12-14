package com.dev.client.module.render;

import com.dev.client.FraydClient;
import com.dev.client.module.ModuleManager;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Set;
import java.util.regex.Pattern;

final class BaseSounds {
	private static final Pattern CONTAINER = Pattern.compile("block\\.[a-z_]*(chest|barrel|shulker_box)[a-z_]*\\.(open|close)");
	private static final Pattern DOOR = Pattern.compile("block\\.[a-z_]*(door|trapdoor|fence_gate)\\.(open|close)");
	private static final Pattern MACHINE = Pattern.compile(
			"block\\.(piston|dispenser|lever|[a-z_]*button|note_block\\.[a-z_]+|comparator|crafter|[a-z_]*pressure_plate|hopper)[a-z_.]*");
	private static final Set<String> PLANT_SOUNDS = Set.of("grass", "crop", "wet_grass", "sweet_berry_bush", "vine", "cave_vines", "hanging_roots",
			"azalea", "azalea_leaves", "flowering_azalea", "big_dripleaf", "small_dripleaf", "lily_pad", "nether_sprouts", "roots", "fungus",
			"spore_blossom", "moss", "moss_carpet", "pink_petals", "leaf_litter", "cactus_flower", "bamboo_sapling", "sapling", "cherry_sapling",
			"nether_wart", "stem", "glow_lichen", "sculk_vein", "snow", "powder_snow", "eyeblossom", "firefly_bush", "dry_grass", "bush");
	private static final double SELF_RANGE = 5.0;
	private static final double PLAYER_RANGE = 12.0;
	private static final double MOB_RANGE = 5.0;
	private static final long KEEP_MILLIS = 300_000L;
	private static final long SNOOZE_MILLIS = 60_000L;
	private static final int UNDERGROUND_DEPTH = 3;
	private static boolean listening;

	private final Long2ObjectOpenHashMap<Hit> hits = new Long2ObjectOpenHashMap<>();
	private final Long2LongOpenHashMap alerted = new Long2LongOpenHashMap();

	static void listen(Minecraft mc) {
		SoundManager sounds = mc.getSoundManager();
		if (listening || sounds == null) {
			return;
		}
		listening = true;
		sounds.addListener(new Listener());
	}

	void clear() {
		this.hits.clear();
		this.alerted.clear();
	}

	Iterable<Hit> hits() {
		return this.hits.values();
	}

	void expire() {
		long now = System.currentTimeMillis();
		Iterator<Hit> iterator = this.hits.values().iterator();
		while (iterator.hasNext()) {
			if (now - iterator.next().last > KEEP_MILLIS) {
				iterator.remove();
			}
		}
	}

	Hit hear(Minecraft mc, SoundInstance sound, boolean machinery) {
		if (sound.isRelative() || mc.level == null || mc.player == null) {
			return null;
		}
		String path = sound.getIdentifier().getPath();
		Kind kind = classify(path, machinery);
		if (kind == null) {
			return null;
		}
		Vec3 at = new Vec3(sound.getX(), sound.getY(), sound.getZ());
		if (mc.player.position().distanceToSqr(at) < SELF_RANGE * SELF_RANGE) {
			return null;
		}
		for (Player player : mc.level.players()) {
			if (player != mc.player && player.position().distanceToSqr(at) < PLAYER_RANGE * PLAYER_RANGE) {
				return null;
			}
		}
		if (kind == Kind.DOOR || kind == Kind.CONTAINER) {
			AABB area = new AABB(at, at).inflate(MOB_RANGE);
			boolean explained = !mc.level.getEntities((Entity) null, area,
					entity -> kind == Kind.DOOR ? entity instanceof Mob : entity.getType() == EntityType.COPPER_GOLEM).isEmpty();
			if (explained) {
				return null;
			}
		}
		BlockPos pos = BlockPos.containing(at);
		boolean underground = pos.getY() < mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - UNDERGROUND_DEPTH;
		long key = BlockPos.asLong(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2);
		Hit hit = this.hits.get(key);
		if (hit == null) {
			hit = new Hit(pos);
			this.hits.put(key, hit);
		}
		hit.counts[kind.ordinal()]++;
		hit.last = System.currentTimeMillis();
		hit.underground |= underground;
		return hit;
	}

	boolean shouldAlert(Hit hit) {
		long area = BlockPos.asLong(hit.pos.getX() >> 6, hit.pos.getY() >> 6, hit.pos.getZ() >> 6);
		long now = System.currentTimeMillis();
		if (now - this.alerted.getOrDefault(area, 0L) < SNOOZE_MILLIS) {
			return false;
		}
		this.alerted.put(area, now);
		return true;
	}

	private static Kind classify(String path, boolean machinery) {
		if (!path.startsWith("block.")) {
			return null;
		}
		if (CONTAINER.matcher(path).matches()) {
			return Kind.CONTAINER;
		}
		if (DOOR.matcher(path).matches()) {
			return Kind.DOOR;
		}
		if (MACHINE.matcher(path).matches()) {
			return machinery ? Kind.MACHINE : null;
		}
		boolean breaking = path.endsWith(".break");
		if (!breaking && !path.endsWith(".place")) {
			return null;
		}
		String material = path.substring("block.".length(), path.lastIndexOf('.'));
		if (PLANT_SOUNDS.contains(material) || material.endsWith("_sapling") || material.endsWith("leaves")) {
			return null;
		}
		return breaking ? Kind.MINING : Kind.BUILDING;
	}

	enum Kind {
		CONTAINER("container"),
		DOOR("door"),
		MINING("mining"),
		BUILDING("building"),
		MACHINE("machinery");

		final String label;

		Kind(String label) {
			this.label = label;
		}
	}

	static final class Hit {
		final BlockPos pos;
		final int[] counts = new int[Kind.values().length];
		long last;
		boolean underground;

		Hit(BlockPos pos) {
			this.pos = pos;
		}

		String describe() {
			StringBuilder text = new StringBuilder();
			for (Kind kind : Kind.values()) {
				int count = this.counts[kind.ordinal()];
				if (count > 0) {
					if (!text.isEmpty()) {
						text.append(", ");
					}
					text.append(kind.label).append(count > 1 ? " x" + count : "");
				}
			}
			return text.toString();
		}

		long ageSeconds() {
			return Mth.floor((System.currentTimeMillis() - this.last) / 1000.0);
		}
	}

	private static final class Listener implements SoundEventListener {
		@Override
		public void onPlaySound(SoundInstance sound, WeighedSoundEvents events, float range) {
			if (FraydClient.isRunning()) {
				ModuleManager.get(DonutFinder.class).onSound(sound);
			}
		}
	}
}
