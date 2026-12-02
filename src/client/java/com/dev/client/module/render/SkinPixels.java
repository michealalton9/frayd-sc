package com.dev.client.module.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class SkinPixels {
	static final float SCALE = 0.9375F / 16.0F;
	private static final int SIZE = 64;
	private static final int MIN_ALPHA = 0x1A;
	private static final int FALLBACK = 0xFF7F7F7F;
	private static final float NECK = 24.0F;
	private static final Map<Identifier, int[]> CACHE = new HashMap<>();

	private SkinPixels() {
	}

	static void clearCache() {
		CACHE.clear();
	}

	static Pixels of(Minecraft mc, AbstractClientPlayer player) {
		PlayerSkin skin = player.getSkin();
		int[] texture = skin(mc, skin.body().texturePath());
		Pose pose = new Pose(player.yBodyRot, Mth.wrapDegrees(player.getYHeadRot() - player.yBodyRot), player.getXRot());
		Pixels pixels = new Pixels();
		for (Part part : parts(skin.model() == PlayerModelType.SLIM)) {
			Set<Long> taken = new HashSet<>();
			emit(texture, part, false, pose, pixels, taken);
			if (texture != null) {
				emit(texture, part, true, pose, pixels, null);
			}
		}
		return pixels;
	}

	private static List<Part> parts(boolean slim) {
		int arm = slim ? 3 : 4;
		return List.of(
				new Part(0, 0, 32, 0, -4, 24, -4, 8, 8, 8, 0.5F, true),
				new Part(16, 16, 16, 32, -4, 12, -2, 8, 12, 4, 0.25F, false),
				new Part(40, 16, 40, 32, -4 - arm, 12, -2, arm, 12, 4, 0.25F, false),
				new Part(32, 48, 48, 48, 4, 12, -2, arm, 12, 4, 0.25F, false),
				new Part(0, 16, 0, 32, -4, 0, -2, 4, 12, 4, 0.25F, false),
				new Part(16, 48, 0, 48, 0, 0, -2, 4, 12, 4, 0.25F, false));
	}

	private static void emit(int[] texture, Part part, boolean overlay, Pose pose, Pixels out, Set<Long> taken) {
		int u = overlay ? part.ou() : part.u();
		int v = overlay ? part.ov() : part.v();
		float inflate = overlay ? part.inflate() : 0.0F;
		int w = part.w();
		int h = part.h();
		int d = part.d();
		float x0 = part.x() - inflate;
		float x1 = part.x() + w + inflate;
		float y0 = part.y() - inflate;
		float y1 = part.y() + h + inflate;
		float z0 = part.z() - inflate;
		float z1 = part.z() + d + inflate;
		float sx = (x1 - x0) / w;
		float sy = (y1 - y0) / h;
		float sz = (z1 - z0) / d;
		float in = overlay ? 0.0F : 0.5F;
		Face face = (tu, tv, x, y, z) -> {
			int color = texture == null ? FALLBACK : texture[tv * SIZE + tu];
			if ((color >>> 24) < MIN_ALPHA) {
				return;
			}
			if (taken != null && !taken.add(key(x, y, z))) {
				return;
			}
			add(out, pose, part.head(), x, y, z, color | 0xFF000000);
		};
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < h; j++) {
				face.add(u + d + i, v + d + j, x0 + (i + 0.5F) * sx, y1 - (j + 0.5F) * sy, z1 - in);
				face.add(u + 2 * d + w + i, v + d + j, x1 - (i + 0.5F) * sx, y1 - (j + 0.5F) * sy, z0 + in);
			}
		}
		for (int i = 0; i < d; i++) {
			for (int j = 0; j < h; j++) {
				face.add(u + i, v + d + j, x0 + in, y1 - (j + 0.5F) * sy, z0 + (i + 0.5F) * sz);
				face.add(u + d + w + i, v + d + j, x1 - in, y1 - (j + 0.5F) * sy, z1 - (i + 0.5F) * sz);
			}
		}
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < d; j++) {
				face.add(u + d + i, v + j, x0 + (i + 0.5F) * sx, y1 - in, z0 + (j + 0.5F) * sz);
				face.add(u + d + w + i, v + j, x0 + (i + 0.5F) * sx, y0 + in, z0 + (j + 0.5F) * sz);
			}
		}
	}

	private static long key(float x, float y, float z) {
		long kx = Math.round(x * 2.0F) & 0xFFFFF;
		long ky = Math.round(y * 2.0F) & 0xFFFFF;
		long kz = Math.round(z * 2.0F) & 0xFFFFF;
		return kx << 40 | ky << 20 | kz;
	}

	private static void add(Pixels out, Pose pose, boolean head, float x, float y, float z, int color) {
		if (head) {
			float rel = y - NECK;
			float pitch = pose.pitch() * Mth.DEG_TO_RAD;
			float py = rel * Mth.cos(pitch) - z * Mth.sin(pitch);
			float pz = rel * Mth.sin(pitch) + z * Mth.cos(pitch);
			float yaw = pose.headYaw() * Mth.DEG_TO_RAD;
			float hx = x * Mth.cos(yaw) - pz * Mth.sin(yaw);
			float hz = x * Mth.sin(yaw) + pz * Mth.cos(yaw);
			x = hx;
			y = py + NECK;
			z = hz;
		}
		float body = pose.bodyYaw() * Mth.DEG_TO_RAD;
		float cos = Mth.cos(body);
		float sin = Mth.sin(body);
		out.add((x * cos - z * sin) * SCALE, y * SCALE, (x * sin + z * cos) * SCALE, color);
	}

	private static int[] skin(Minecraft mc, Identifier id) {
		int[] cached = CACHE.get(id);
		if (cached != null) {
			return cached;
		}
		int[] pixels = read(mc, id);
		if (pixels != null) {
			CACHE.put(id, pixels);
		}
		return pixels;
	}

	private static int[] read(Minecraft mc, Identifier id) {
		try {
			if (mc.getTextureManager().getTexture(id) instanceof DynamicTexture dynamic && dynamic.getPixels() != null) {
				return copy(dynamic.getPixels());
			}
			Optional<Resource> resource = mc.getResourceManager().getResource(id);
			if (resource.isEmpty()) {
				return null;
			}
			try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
				return copy(image);
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static int[] copy(NativeImage image) {
		int factor = Math.max(1, image.getWidth() / SIZE);
		int rows = Math.min(SIZE, image.getHeight() / factor);
		int[] pixels = new int[SIZE * SIZE];
		for (int y = 0; y < rows; y++) {
			for (int x = 0; x < SIZE; x++) {
				pixels[y * SIZE + x] = image.getPixel(x * factor, y * factor);
			}
		}
		return pixels;
	}

	private interface Face {
		void add(int u, int v, float x, float y, float z);
	}

	private record Part(int u, int v, int ou, int ov, float x, float y, float z, int w, int h, int d, float inflate, boolean head) {
	}

	private record Pose(float bodyYaw, float headYaw, float pitch) {
	}

	static final class Pixels {
		float[] x = new float[1024];
		float[] y = new float[1024];
		float[] z = new float[1024];
		int[] color = new int[1024];
		int count;

		private void add(float px, float py, float pz, int argb) {
			if (this.count == this.x.length) {
				int size = this.count * 2;
				this.x = Arrays.copyOf(this.x, size);
				this.y = Arrays.copyOf(this.y, size);
				this.z = Arrays.copyOf(this.z, size);
				this.color = Arrays.copyOf(this.color, size);
			}
			this.x[this.count] = px;
			this.y[this.count] = py;
			this.z[this.count] = pz;
			this.color[this.count] = argb;
			this.count++;
		}
	}
}
