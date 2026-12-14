package com.dev.client.module.render;

import com.dev.Frayd;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

final class SeedMapTerrain {
	static final int SIZE = 128;
	private static final int[] STEPS = {4, 8, 16, 32, 64, 128, 256, 512};
	private static final int MAX_TILES = 192;
	private static final int MAX_IN_FLIGHT = 4;
	private static final int UNKNOWN_COLOR = 0xFF6E6E6E;
	private static final int FLAT_SHADE = 128;
	private static final double SLOPE_LIGHT = 0.35;
	private static final double MAX_LIGHT = 0.4;
	private static final double DEPTH_DARKEN = 40.0;
	private static final double MAX_DEPTH_DARKEN = 0.45;
	private static final float GREY_LEVEL = 0.55F;
	private static final AtomicInteger IDS = new AtomicInteger();
	private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
		Thread thread = new Thread(runnable, "Frayd SeedMap Terrain");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	private final Map<Key, Tile> tiles = new ConcurrentHashMap<>();
	private final Set<Key> requested = ConcurrentHashMap.newKeySet();
	private final Map<Holder<Biome>, Integer> indices = new ConcurrentHashMap<>();
	private final AtomicInteger epoch = new AtomicInteger();
	private final AtomicInteger inFlight = new AtomicInteger();
	private StructureWorld world;
	private Set<MapBiome> highlighted = Set.of();
	private boolean highlighting;
	private int colorVersion;
	private long frame;

	void configure(StructureWorld world) {
		if (world == this.world) {
			return;
		}
		this.world = world;
		this.epoch.incrementAndGet();
		this.requested.clear();
		this.indices.clear();
		for (Tile tile : this.tiles.values()) {
			tile.release();
		}
		this.tiles.clear();
	}

	void setHighlight(boolean on, Set<MapBiome> biomes) {
		if (on != this.highlighting || on && !biomes.equals(this.highlighted)) {
			this.highlighting = on;
			this.highlighted = Set.copyOf(biomes);
			this.colorVersion++;
		}
	}

	boolean isBusy() {
		return this.inFlight.get() > 0;
	}

	static int stepFor(double scale, int detail) {
		double limit = scale * Math.pow(2.0, 4 - detail);
		int step = STEPS[0];
		for (int candidate : STEPS) {
			if (candidate <= limit) {
				step = candidate;
			}
		}
		return step;
	}

	void draw(GuiGraphics graphics, double centerX, double centerZ, double scale, int detail, int width, int height) {
		this.frame++;
		double minX = centerX - width / 2.0 * scale;
		double minZ = centerZ - height / 2.0 * scale;
		double maxX = centerX + width / 2.0 * scale;
		double maxZ = centerZ + height / 2.0 * scale;
		int wanted = stepFor(scale, detail);
		for (int i = STEPS.length - 1; i >= 0; i--) {
			int step = STEPS[i];
			if (step < wanted) {
				continue;
			}
			int span = SIZE * step;
			for (int tileX = Math.floorDiv((int) Math.floor(minX), span); tileX <= Math.floorDiv((int) Math.floor(maxX), span); tileX++) {
				for (int tileZ = Math.floorDiv((int) Math.floor(minZ), span); tileZ <= Math.floorDiv((int) Math.floor(maxZ), span); tileZ++) {
					Tile tile = this.tiles.get(new Key(step, tileX, tileZ));
					if (tile == null) {
						continue;
					}
					tile.lastUsed = this.frame;
					Identifier texture = texture(tile);
					float x = (float) ((tileX * (double) span - centerX) / scale + width / 2.0);
					float y = (float) ((tileZ * (double) span - centerZ) / scale + height / 2.0);
					float size = (float) (span / scale);
					graphics.pose().pushMatrix();
					graphics.pose().translate(x, y);
					graphics.pose().scale(size / SIZE, size / SIZE);
					graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0F, 0.0F, SIZE, SIZE, SIZE, SIZE);
					graphics.pose().popMatrix();
				}
			}
		}
		requestMissing(wanted, minX, minZ, maxX, maxZ, centerX, centerZ);
		evict();
	}

	MapBiome biomeAt(double x, double z) {
		for (int step : STEPS) {
			int span = SIZE * step;
			int blockX = Mth.floor(x);
			int blockZ = Mth.floor(z);
			Tile tile = this.tiles.get(new Key(step, Math.floorDiv(blockX, span), Math.floorDiv(blockZ, span)));
			if (tile != null) {
				int i = Math.floorMod(blockX, span) / step;
				int k = Math.floorMod(blockZ, span) / step;
				return MapBiome.byIndex(tile.biomes[k * SIZE + i]);
			}
		}
		return null;
	}

	private void requestMissing(int step, double minX, double minZ, double maxX, double maxZ, double centerX, double centerZ) {
		StructureWorld world = this.world;
		if (world == null) {
			return;
		}
		int span = SIZE * step;
		List<Key> missing = new ArrayList<>();
		for (int tileX = Math.floorDiv((int) Math.floor(minX), span); tileX <= Math.floorDiv((int) Math.floor(maxX), span); tileX++) {
			for (int tileZ = Math.floorDiv((int) Math.floor(minZ), span); tileZ <= Math.floorDiv((int) Math.floor(maxZ), span); tileZ++) {
				Key key = new Key(step, tileX, tileZ);
				if (!this.tiles.containsKey(key) && !this.requested.contains(key)) {
					missing.add(key);
				}
			}
		}
		missing.sort(Comparator.comparingDouble(key -> {
			double dx = (key.x() + 0.5) * span - centerX;
			double dz = (key.z() + 0.5) * span - centerZ;
			return dx * dx + dz * dz;
		}));
		for (Key key : missing) {
			if (this.inFlight.get() >= MAX_IN_FLIGHT) {
				break;
			}
			request(world, key);
		}
	}

	private void request(StructureWorld world, Key key) {
		this.requested.add(key);
		this.inFlight.incrementAndGet();
		int myEpoch = this.epoch.get();
		CompletableFuture.supplyAsync(() -> this.epoch.get() != myEpoch ? null : compute(world, key, () -> this.epoch.get() != myEpoch), EXECUTOR)
				.whenComplete((tile, error) -> {
					this.inFlight.decrementAndGet();
					if (error != null) {
						Frayd.LOGGER.warn("SeedMap Viewer: terrain tile failed", error);
					}
					if (this.epoch.get() != myEpoch) {
						return;
					}
					if (tile != null) {
						tile.lastUsed = this.frame;
						this.tiles.put(key, tile);
					} else if (error == null) {
						this.requested.remove(key);
					}
				});
	}

	private Tile compute(StructureWorld world, Key key, BooleanSupplier cancelled) {
		int step = key.step();
		int minX = key.x() * SIZE * step;
		int minZ = key.z() * SIZE * step;
		boolean surface = world.dimension() == Level.OVERWORLD;
		int grid = step * 2;
		int count = SIZE / 2 + 2;
		double[] heights = new double[count * count];
		if (surface) {
			DensityFunction level = world.randomState().router().preliminarySurfaceLevel();
			for (int j = 0; j < count; j++) {
				if (cancelled.getAsBoolean()) {
					return null;
				}
				for (int i = 0; i < count; i++) {
					heights[j * count + i] = level.compute(new DensityFunction.SinglePointContext(minX + (i - 1) * grid, 0, minZ + (j - 1) * grid));
				}
			}
		}
		BiomeSource source = world.generator().getBiomeSource();
		Climate.Sampler sampler = world.randomState().sampler();
		int seaLevel = world.generator().getSeaLevel();
		short[] biomes = new short[SIZE * SIZE];
		byte[] shades = new byte[SIZE * SIZE];
		for (int k = 0; k < SIZE; k++) {
			if (cancelled.getAsBoolean()) {
				return null;
			}
			for (int i = 0; i < SIZE; i++) {
				int x = minX + i * step;
				int z = minZ + k * step;
				double h = surface ? height(heights, count, i, k) : 64.0;
				int quartY = surface ? Mth.floor(h) >> 2 : 16;
				Holder<Biome> biome = world.shownBiome(source.getNoiseBiome((x + step / 2) >> 2, quartY, (z + step / 2) >> 2, sampler));
				int index = indexOf(biome);
				biomes[k * SIZE + i] = (short) index;
				MapBiome mapBiome = MapBiome.byIndex(index);
				double light = 1.0;
				if (surface) {
					if (mapBiome != null && mapBiome.water()) {
						light -= Math.min(MAX_DEPTH_DARKEN, Math.max(0.0, seaLevel - h) / DEPTH_DARKEN);
					} else {
						double slope = (h - height(heights, count, i - 1, k) + h - height(heights, count, i, k - 1)) / step;
						light += Mth.clamp(slope * SLOPE_LIGHT, -MAX_LIGHT, MAX_LIGHT);
					}
				}
				shades[k * SIZE + i] = (byte) Mth.clamp(Math.round(light * FLAT_SHADE), 0, 255);
			}
		}
		return new Tile(key, biomes, shades);
	}

	private static double height(double[] heights, int count, int i, int k) {
		double u = i / 2.0 + 1.0;
		double v = k / 2.0 + 1.0;
		int i0 = (int) Math.floor(u);
		int k0 = (int) Math.floor(v);
		double fu = u - i0;
		double fv = v - k0;
		int i1 = Math.min(i0 + 1, count - 1);
		int k1 = Math.min(k0 + 1, count - 1);
		double top = Mth.lerp(fu, heights[k0 * count + i0], heights[k0 * count + i1]);
		double bottom = Mth.lerp(fu, heights[k1 * count + i0], heights[k1 * count + i1]);
		return Mth.lerp(fv, top, bottom);
	}

	private int indexOf(Holder<Biome> biome) {
		return this.indices.computeIfAbsent(biome, holder -> holder.unwrapKey()
				.map(key -> MapBiome.of(key.identifier()))
				.map(MapBiome::index)
				.orElse(-1));
	}

	private Identifier texture(Tile tile) {
		if (tile.texture == null) {
			NativeImage image = new NativeImage(SIZE, SIZE, false);
			tile.image = new DynamicTexture(() -> "Frayd SeedMap terrain", image);
			tile.texture = Frayd.id("dynamic/seedmap_terrain/" + IDS.incrementAndGet());
			Minecraft.getInstance().getTextureManager().register(tile.texture, tile.image);
		}
		if (tile.coloredVersion != this.colorVersion) {
			tile.coloredVersion = this.colorVersion;
			NativeImage pixels = tile.image.getPixels();
			for (int k = 0; k < SIZE; k++) {
				for (int i = 0; i < SIZE; i++) {
					pixels.setPixel(i, k, color(tile.biomes[k * SIZE + i], tile.shades[k * SIZE + i] & 0xFF));
				}
			}
			tile.image.upload();
		}
		return tile.texture;
	}

	private int color(int index, int shade) {
		MapBiome biome = MapBiome.byIndex(index);
		int base = biome != null ? biome.color() : UNKNOWN_COLOR;
		float light = shade / (float) FLAT_SHADE;
		int red = base >> 16 & 0xFF;
		int green = base >> 8 & 0xFF;
		int blue = base & 0xFF;
		if (this.highlighting && (biome == null || !this.highlighted.contains(biome))) {
			int grey = Math.round((red * 0.299F + green * 0.587F + blue * 0.114F) * GREY_LEVEL);
			red = grey;
			green = grey;
			blue = grey;
		}
		red = Mth.clamp(Math.round(red * light), 0, 255);
		green = Mth.clamp(Math.round(green * light), 0, 255);
		blue = Mth.clamp(Math.round(blue * light), 0, 255);
		return 0xFF000000 | red << 16 | green << 8 | blue;
	}

	private void evict() {
		if (this.tiles.size() <= MAX_TILES) {
			return;
		}
		List<Tile> stale = new ArrayList<>();
		for (Tile tile : this.tiles.values()) {
			if (tile.lastUsed != this.frame) {
				stale.add(tile);
			}
		}
		stale.sort(Comparator.comparingLong(tile -> tile.lastUsed));
		for (int i = 0; i < stale.size() && this.tiles.size() > MAX_TILES; i++) {
			Tile tile = stale.get(i);
			this.tiles.remove(tile.key);
			this.requested.remove(tile.key);
			tile.release();
		}
	}

	record Key(int step, int x, int z) {
	}

	private static final class Tile {
		private final Key key;
		private final short[] biomes;
		private final byte[] shades;
		private Identifier texture;
		private DynamicTexture image;
		private int coloredVersion = -1;
		private volatile long lastUsed;

		private Tile(Key key, short[] biomes, byte[] shades) {
			this.key = key;
			this.biomes = biomes;
			this.shades = shades;
		}

		private void release() {
			if (this.texture != null) {
				Identifier id = this.texture;
				this.texture = null;
				this.image = null;
				Minecraft.getInstance().execute(() -> Minecraft.getInstance().getTextureManager().release(id));
			}
		}
	}
}
