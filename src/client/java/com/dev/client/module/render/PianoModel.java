package com.dev.client.module.render;

import com.dev.Frayd;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

final class PianoModel {
	private static final Identifier SOURCE = Frayd.id("models/kill_effect/piano.bbmodel");
	private static final String[] FACES = {"west", "east", "down", "up", "north", "south"};
	private static final float UNIT = 1.0F / 16.0F;
	private static PianoModel loaded;
	private static boolean failed;

	final List<Element> elements;
	final List<Identifier> textures;
	final float[] min;
	final float[] max;

	private PianoModel(List<Element> elements, List<Identifier> textures, float[] min, float[] max) {
		this.elements = elements;
		this.textures = textures;
		this.min = min;
		this.max = max;
	}

	static PianoModel get(Minecraft mc) {
		if (loaded == null && !failed) {
			try {
				loaded = load(mc);
			} catch (Exception e) {
				failed = true;
				Frayd.LOGGER.warn("Could not load the Kill Effects piano model", e);
			}
		}
		return loaded;
	}

	float centerX() {
		return (this.min[0] + this.max[0]) / 2.0F;
	}

	float centerZ() {
		return (this.min[2] + this.max[2]) / 2.0F;
	}

	float halfWidth() {
		float x = (this.max[0] - this.min[0]) / 2.0F;
		float z = (this.max[2] - this.min[2]) / 2.0F;
		return (float) Math.sqrt(x * x + z * z) * UNIT;
	}

	float height() {
		return (this.max[1] - this.min[1]) * UNIT;
	}

	private static PianoModel load(Minecraft mc) throws Exception {
		Optional<Resource> resource = mc.getResourceManager().getResource(SOURCE);
		if (resource.isEmpty()) {
			throw new IllegalStateException("missing " + SOURCE);
		}
		JsonObject root;
		try (Reader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
			root = JsonParser.parseReader(reader).getAsJsonObject();
		}
		JsonObject resolution = root.getAsJsonObject("resolution");
		float uvWidth = resolution.get("width").getAsFloat();
		float uvHeight = resolution.get("height").getAsFloat();
		List<Identifier> textures = new ArrayList<>();
		JsonArray textureList = root.getAsJsonArray("textures");
		for (int i = 0; i < textureList.size(); i++) {
			textures.add(texture(mc, textureList.get(i).getAsJsonObject(), i));
		}
		List<Element> elements = new ArrayList<>();
		float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (JsonElement json : root.getAsJsonArray("elements")) {
			JsonObject object = json.getAsJsonObject();
			if (!"cube".equals(object.has("type") ? object.get("type").getAsString() : "cube")
					|| (object.has("export") && !object.get("export").getAsBoolean())) {
				continue;
			}
			Element element = element(object, uvWidth, uvHeight, textures.size());
			elements.add(element);
			for (int i = 0; i < 8; i++) {
				Vector3f corner = element.place(new Vector3f(
						(i & 1) == 0 ? element.from[0] : element.to[0],
						(i & 2) == 0 ? element.from[1] : element.to[1],
						(i & 4) == 0 ? element.from[2] : element.to[2]));
				min[0] = Math.min(min[0], corner.x);
				min[1] = Math.min(min[1], corner.y);
				min[2] = Math.min(min[2], corner.z);
				max[0] = Math.max(max[0], corner.x);
				max[1] = Math.max(max[1], corner.y);
				max[2] = Math.max(max[2], corner.z);
			}
		}
		if (elements.isEmpty() || textures.isEmpty()) {
			throw new IllegalStateException("empty model");
		}
		return new PianoModel(elements, textures, min, max);
	}

	private static Identifier texture(Minecraft mc, JsonObject json, int index) throws Exception {
		String source = json.get("source").getAsString();
		int comma = source.indexOf(',');
		byte[] bytes = Base64.getDecoder().decode(source.substring(comma + 1));
		NativeImage image = NativeImage.read(bytes);
		Identifier id = Frayd.id("dynamic/kill_effect/piano_" + index);
		mc.getTextureManager().register(id, new DynamicTexture(() -> "Frayd piano " + index, image));
		return id;
	}

	private static Element element(JsonObject json, float uvWidth, float uvHeight, int textureCount) {
		float[] from = floats(json.getAsJsonArray("from"));
		float[] to = floats(json.getAsJsonArray("to"));
		float[] origin = json.has("origin") ? floats(json.getAsJsonArray("origin")) : new float[3];
		float[] degrees = json.has("rotation") ? floats(json.getAsJsonArray("rotation")) : new float[3];
		Quaternionf rotation = new Quaternionf().rotationZYX(degrees[2] * Mth.DEG_TO_RAD, degrees[1] * Mth.DEG_TO_RAD,
				degrees[0] * Mth.DEG_TO_RAD);
		Face[] faces = new Face[6];
		JsonObject faceJson = json.getAsJsonObject("faces");
		for (int i = 0; i < 6; i++) {
			if (faceJson == null || !faceJson.has(FACES[i])) {
				continue;
			}
			JsonObject face = faceJson.getAsJsonObject(FACES[i]);
			if (!face.has("uv") || !face.has("texture") || face.get("texture").isJsonNull()) {
				continue;
			}
			int texture = face.get("texture").getAsInt();
			if (texture < 0 || texture >= textureCount) {
				continue;
			}
			float[] uv = floats(face.getAsJsonArray("uv"));
			faces[i] = new Face(texture, uv[0] / uvWidth, uv[1] / uvHeight, uv[2] / uvWidth, uv[3] / uvHeight);
		}
		return new Element(from, to, origin, rotation, faces);
	}

	private static float[] floats(JsonArray array) {
		float[] values = new float[array.size()];
		for (int i = 0; i < values.length; i++) {
			values[i] = array.get(i).getAsFloat();
		}
		return values;
	}

	static void emit(VertexConsumer consumer, PoseStack.Pose pose, Element element, float[] lo, float[] hi, Vector3f pivot,
			Quaternionf rotation, Vector3f position, int light, int alpha, int texture) {
		Vector3f point = new Vector3f();
		Vector3f normal = new Vector3f();
		float[] corner = new float[3];
		for (int face = 0; face < 6; face++) {
			Face uv = element.faces[face];
			if (uv == null || uv.texture != texture) {
				continue;
			}
			int axis = face / 2;
			boolean high = (face & 1) == 1;
			int b = (axis + 1) % 3;
			int c = (axis + 2) % 3;
			rotation.transform(normal.set(axis == 0 ? (high ? 1 : -1) : 0, axis == 1 ? (high ? 1 : -1) : 0, axis == 2 ? (high ? 1 : -1) : 0));
			for (int i = 0; i < 4; i++) {
				int step = high ? i : 3 - i;
				corner[axis] = high ? hi[axis] : lo[axis];
				corner[b] = step == 1 || step == 2 ? hi[b] : lo[b];
				corner[c] = step >= 2 ? hi[c] : lo[c];
				float u = Mth.lerp(element.uFraction(face, corner), uv.u1, uv.u2);
				float v = Mth.lerp(element.vFraction(face, corner), uv.v1, uv.v2);
				rotation.transform(point.set(corner[0] - pivot.x, corner[1] - pivot.y, corner[2] - pivot.z).mul(UNIT)).add(position);
				consumer.addVertex(pose, point.x, point.y, point.z)
						.setColor(alpha << 24 | 0xFFFFFF)
						.setUv(u, v)
						.setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(light)
						.setNormal(pose, normal.x, normal.y, normal.z);
			}
		}
	}

	record Face(int texture, float u1, float v1, float u2, float v2) {
	}

	static final class Element {
		final float[] from;
		final float[] to;
		final float[] origin;
		final Quaternionf rotation;
		final Face[] faces;

		Element(float[] from, float[] to, float[] origin, Quaternionf rotation, Face[] faces) {
			this.from = from;
			this.to = to;
			this.origin = origin;
			this.rotation = rotation;
			this.faces = faces;
		}

		Vector3f place(Vector3f point) {
			point.sub(this.origin[0], this.origin[1], this.origin[2]);
			this.rotation.transform(point);
			return point.add(this.origin[0], this.origin[1], this.origin[2]);
		}

		private float fraction(int axis, float value, boolean reversed) {
			float size = this.to[axis] - this.from[axis];
			if (Math.abs(size) < 1.0E-4F) {
				return 0.0F;
			}
			float t = (value - this.from[axis]) / size;
			return reversed ? 1.0F - t : t;
		}

		float uFraction(int face, float[] corner) {
			return switch (face) {
				case 0 -> fraction(2, corner[2], false);
				case 1 -> fraction(2, corner[2], true);
				case 4 -> fraction(0, corner[0], true);
				case 5 -> fraction(0, corner[0], false);
				default -> fraction(0, corner[0], false);
			};
		}

		float vFraction(int face, float[] corner) {
			return switch (face) {
				case 2 -> fraction(2, corner[2], true);
				case 3 -> fraction(2, corner[2], false);
				default -> fraction(1, corner[1], true);
			};
		}
	}
}
