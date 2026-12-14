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
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class CosmeticModel {
	private static final Map<String, CosmeticModel> LOADED = new HashMap<>();
	private static final Set<String> FAILED = new HashSet<>();
	private static final float UNIT = 1.0F / 16.0F;
	private static final float FEET = 24.0F;
	private static final int STRIDE = 8;

	private static final String[] CUBE_FACES = {"north", "south", "east", "west", "up", "down"};

	private final List<Layer> layers;

	private CosmeticModel(List<Layer> layers) {
		this.layers = layers;
	}

	static CosmeticModel get(Minecraft mc, Cosmetic cosmetic) {
		String name = cosmetic.model();
		CosmeticModel model = LOADED.get(name);
		if (model == null && !FAILED.contains(name)) {
			try {
				model = load(mc, name, cosmetic.flashPart());
				LOADED.put(name, model);
			} catch (Exception e) {
				FAILED.add(name);
				Frayd.LOGGER.warn("Could not load the cosmetic model " + name, e);
			}
		}
		return model;
	}

	void submit(SubmitNodeCollector collector, PoseStack poseStack, int light, float flash) {
		int rest = Math.round(255.0F * (1.0F - flash));
		int tint = 0xFFFF0000 | rest << 8 | rest;
		int glow = 0xFF000000 | Math.round(255.0F * flash) << 16;
		for (Layer layer : this.layers) {
			float[] data = layer.data();
			if (data.length == 0) {
				continue;
			}
			int layerLight = layer.emissive() ? LightTexture.FULL_BRIGHT : light;
			int color = layer.flash() ? tint : -1;
			collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutNoCull(layer.texture()), (pose, consumer) -> emit(consumer, pose, data, layerLight, color));
			if (layer.flash() && flash > 0.0F) {
				collector.submitCustomGeometry(poseStack, RenderTypes.eyes(layer.texture()), (pose, consumer) -> emit(consumer, pose, data, LightTexture.FULL_BRIGHT, glow));
			}
		}
	}

	private static void emit(VertexConsumer consumer, PoseStack.Pose pose, float[] data, int light, int color) {
		for (int i = 0; i < data.length; i += STRIDE) {
			consumer.addVertex(pose, data[i], data[i + 1], data[i + 2])
					.setColor(color)
					.setUv(data[i + 3], data[i + 4])
					.setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light)
					.setNormal(pose, data[i + 5], data[i + 6], data[i + 7]);
		}
	}

	private static CosmeticModel load(Minecraft mc, String name, String flashPart) throws Exception {
		Identifier source = Frayd.id("models/cosmetics/" + name + ".bbmodel");
		Optional<Resource> resource = mc.getResourceManager().getResource(source);
		if (resource.isEmpty()) {
			throw new IllegalStateException("missing " + source);
		}
		JsonObject root;
		try (Reader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
			root = JsonParser.parseReader(reader).getAsJsonObject();
		}
		JsonObject resolution = root.getAsJsonObject("resolution");
		float defaultWidth = resolution == null ? 16.0F : resolution.get("width").getAsFloat();
		float defaultHeight = resolution == null ? 16.0F : resolution.get("height").getAsFloat();
		List<Identifier> textures = new ArrayList<>();
		List<Boolean> emissive = new ArrayList<>();
		List<float[]> uvSizes = new ArrayList<>();
		JsonArray textureList = root.getAsJsonArray("textures");
		for (int i = 0; i < textureList.size(); i++) {
			JsonObject texture = textureList.get(i).getAsJsonObject();
			textures.add(texture(mc, texture, name, i));
			String textureName = texture.has("name") ? texture.get("name").getAsString() : "";
			int dot = textureName.lastIndexOf('.');
			emissive.add((dot < 0 ? textureName : textureName.substring(0, dot)).endsWith("_e"));
			uvSizes.add(new float[] {
					texture.has("uv_width") ? texture.get("uv_width").getAsFloat() : defaultWidth,
					texture.has("uv_height") ? texture.get("uv_height").getAsFloat() : defaultHeight});
		}
		if (textures.isEmpty()) {
			throw new IllegalStateException("no texture");
		}
		Map<String, JsonObject> elements = new HashMap<>();
		for (JsonElement element : root.getAsJsonArray("elements")) {
			JsonObject object = element.getAsJsonObject();
			elements.put(object.get("uuid").getAsString(), object);
		}
		Map<String, JsonObject> groups = new HashMap<>();
		if (root.has("groups")) {
			for (JsonElement group : root.getAsJsonArray("groups")) {
				JsonObject object = group.getAsJsonObject();
				groups.put(object.get("uuid").getAsString(), object);
			}
		}
		int count = textures.size();
		List<List<Float>> out = new ArrayList<>();
		for (int i = 0; i < count * 2; i++) {
			out.add(new ArrayList<>());
		}
		walk(root.getAsJsonArray("outliner"), new Matrix4f(), elements, groups, uvSizes, flashPart, out);
		List<Layer> layers = new ArrayList<>();
		for (int index = 0; index < out.size(); index++) {
			List<Float> values = out.get(index);
			float[] data = new float[values.size()];
			for (int i = 0; i < data.length; i++) {
				data[i] = values.get(i);
			}
			int texture = index % count;
			layers.add(new Layer(textures.get(texture), emissive.get(texture), index >= count, data));
		}
		return new CosmeticModel(layers);
	}

	private static void walk(JsonArray children, Matrix4f parent, Map<String, JsonObject> elements, Map<String, JsonObject> groups,
			List<float[]> uvSizes, String flashPart, List<List<Float>> out) {
		for (JsonElement child : children) {
			if (child.isJsonPrimitive()) {
				JsonObject element = elements.get(child.getAsString());
				if (element != null && !(element.has("export") && !element.get("export").getAsBoolean())) {
					boolean flash = flashPart != null && element.has("name") && flashPart.equals(element.get("name").getAsString());
					List<List<Float>> target = flash ? out.subList(out.size() / 2, out.size()) : out.subList(0, out.size() / 2);
					if ("mesh".equals(element.has("type") ? element.get("type").getAsString() : "cube")) {
						element(element, parent, uvSizes, target);
					} else {
						cube(element, parent, uvSizes, target);
					}
				}
				continue;
			}
			JsonObject entry = child.getAsJsonObject();
			JsonObject group = entry.has("uuid") && groups.containsKey(entry.get("uuid").getAsString())
					? groups.get(entry.get("uuid").getAsString()) : entry;
			if (group.has("export") && !group.get("export").getAsBoolean()) {
				continue;
			}
			Matrix4f matrix = transform(new Matrix4f(parent), group);
			if (entry.has("children")) {
				walk(entry.getAsJsonArray("children"), matrix, elements, groups, uvSizes, flashPart, out);
			}
		}
	}

	private static Matrix4f transform(Matrix4f matrix, JsonObject object) {
		float[] origin = object.has("origin") ? floats(object.getAsJsonArray("origin")) : new float[3];
		float[] degrees = object.has("rotation") ? floats(object.getAsJsonArray("rotation")) : new float[3];
		return matrix.translate(origin[0], origin[1], origin[2])
				.rotate(new Quaternionf().rotationZYX(degrees[2] * Mth.DEG_TO_RAD, degrees[1] * Mth.DEG_TO_RAD, degrees[0] * Mth.DEG_TO_RAD))
				.translate(-origin[0], -origin[1], -origin[2]);
	}

	private static void cube(JsonObject json, Matrix4f parent, List<float[]> uvSizes, List<List<Float>> out) {
		if (!json.has("from") || !json.has("to") || !json.has("faces")) {
			return;
		}
		float inflate = json.has("inflate") ? json.get("inflate").getAsFloat() : 0.0F;
		float[] from = floats(json.getAsJsonArray("from"));
		float[] to = floats(json.getAsJsonArray("to"));
		float x0 = Math.min(from[0], to[0]) - inflate;
		float y0 = Math.min(from[1], to[1]) - inflate;
		float z0 = Math.min(from[2], to[2]) - inflate;
		float x1 = Math.max(from[0], to[0]) + inflate;
		float y1 = Math.max(from[1], to[1]) + inflate;
		float z1 = Math.max(from[2], to[2]) + inflate;
		Matrix4f matrix = transform(new Matrix4f(parent), json);
		Matrix3f normals = new Matrix3f(matrix);
		JsonObject faces = json.getAsJsonObject("faces");
		Vector3f point = new Vector3f();
		Vector3f normal = new Vector3f();
		for (String side : CUBE_FACES) {
			if (!faces.has(side)) {
				continue;
			}
			JsonObject face = faces.getAsJsonObject(side);
			if (!face.has("texture") || face.get("texture").isJsonNull() || !face.has("uv")) {
				continue;
			}
			int texture = face.get("texture").getAsInt();
			if (texture < 0 || texture >= out.size()) {
				continue;
			}
			float[][] corners = switch (side) {
				case "north" -> new float[][] {{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}};
				case "south" -> new float[][] {{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}};
				case "east" -> new float[][] {{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}};
				case "west" -> new float[][] {{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}};
				case "up" -> new float[][] {{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
				default -> new float[][] {{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}};
			};
			switch (side) {
				case "north" -> normal.set(0.0F, 0.0F, -1.0F);
				case "south" -> normal.set(0.0F, 0.0F, 1.0F);
				case "east" -> normal.set(1.0F, 0.0F, 0.0F);
				case "west" -> normal.set(-1.0F, 0.0F, 0.0F);
				case "up" -> normal.set(0.0F, 1.0F, 0.0F);
				default -> normal.set(0.0F, -1.0F, 0.0F);
			}
			normals.transform(normal).normalize();
			float[] uv = floats(face.getAsJsonArray("uv"));
			float[][] uvs = {{uv[0], uv[1]}, {uv[2], uv[1]}, {uv[2], uv[3]}, {uv[0], uv[3]}};
			int turns = face.has("rotation") ? Math.floorMod(face.get("rotation").getAsInt() / 90, 4) : 0;
			float[] size = uvSizes.get(texture);
			List<Float> target = out.get(texture);
			for (int i = 0; i < 4; i++) {
				float[] corner = corners[i];
				float[] cornerUv = uvs[Math.floorMod(i - turns, 4)];
				matrix.transformPosition(point.set(corner[0], corner[1], corner[2]));
				target.add(-point.x * UNIT);
				target.add((FEET - point.y) * UNIT);
				target.add(point.z * UNIT);
				target.add(cornerUv[0] / size[0]);
				target.add(cornerUv[1] / size[1]);
				target.add(-normal.x);
				target.add(-normal.y);
				target.add(normal.z);
			}
		}
	}

	private static void element(JsonObject json, Matrix4f parent, List<float[]> uvSizes, List<List<Float>> out) {
		float[] origin = json.has("origin") ? floats(json.getAsJsonArray("origin")) : new float[3];
		float[] degrees = json.has("rotation") ? floats(json.getAsJsonArray("rotation")) : new float[3];
		Matrix4f matrix = new Matrix4f(parent).translate(origin[0], origin[1], origin[2])
				.rotate(new Quaternionf().rotationXYZ(degrees[0] * Mth.DEG_TO_RAD, degrees[1] * Mth.DEG_TO_RAD, degrees[2] * Mth.DEG_TO_RAD));
		Matrix3f normals = new Matrix3f(matrix);
		Map<String, float[]> vertices = new HashMap<>();
		JsonObject vertexJson = json.getAsJsonObject("vertices");
		for (Map.Entry<String, JsonElement> entry : vertexJson.entrySet()) {
			vertices.put(entry.getKey(), floats(entry.getValue().getAsJsonArray()));
		}
		List<JsonObject> faces = new ArrayList<>();
		for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("faces").entrySet()) {
			faces.add(entry.getValue().getAsJsonObject());
		}
		float volume = 0.0F;
		for (JsonObject face : faces) {
			JsonArray keys = face.getAsJsonArray("vertices");
			float[] a = vertices.get(keys.get(0).getAsString());
			for (int i = 1; i + 1 < keys.size(); i++) {
				float[] b = vertices.get(keys.get(i).getAsString());
				float[] c = vertices.get(keys.get(i + 1).getAsString());
				if (a != null && b != null && c != null) {
					volume += a[0] * (b[1] * c[2] - b[2] * c[1]) + a[1] * (b[2] * c[0] - b[0] * c[2]) + a[2] * (b[0] * c[1] - b[1] * c[0]);
				}
			}
		}
		float sign = volume < 0.0F ? -1.0F : 1.0F;
		Vector3f point = new Vector3f();
		Vector3f normal = new Vector3f();
		for (JsonObject face : faces) {
			if (!face.has("texture") || face.get("texture").isJsonNull()) {
				continue;
			}
			int texture = face.get("texture").getAsInt();
			JsonArray keys = face.getAsJsonArray("vertices");
			JsonObject uv = face.getAsJsonObject("uv");
			if (texture < 0 || texture >= out.size() || uv == null || keys.size() < 3 || keys.size() > 4) {
				continue;
			}
			float[][] corners = new float[keys.size()][];
			float[][] uvs = new float[keys.size()][];
			boolean complete = true;
			for (int i = 0; i < keys.size(); i++) {
				String key = keys.get(i).getAsString();
				corners[i] = vertices.get(key);
				uvs[i] = uv.has(key) ? floats(uv.getAsJsonArray(key)) : null;
				complete &= corners[i] != null && uvs[i] != null;
			}
			if (!complete) {
				continue;
			}
			newell(corners, normal);
			normals.transform(normal.mul(sign)).normalize();
			float[] size = uvSizes.get(texture);
			List<Float> target = out.get(texture);
			for (int i = 0; i < 4; i++) {
				int index = Math.min(i, corners.length - 1);
				float[] corner = corners[index];
				matrix.transformPosition(point.set(corner[0], corner[1], corner[2]));
				target.add(-point.x * UNIT);
				target.add((FEET - point.y) * UNIT);
				target.add(point.z * UNIT);
				target.add(uvs[index][0] / size[0]);
				target.add(uvs[index][1] / size[1]);
				target.add(-normal.x);
				target.add(-normal.y);
				target.add(normal.z);
			}
		}
	}

	private static void newell(float[][] corners, Vector3f normal) {
		normal.set(0.0F);
		for (int i = 0; i < corners.length; i++) {
			float[] a = corners[i];
			float[] b = corners[(i + 1) % corners.length];
			normal.x += (a[1] - b[1]) * (a[2] + b[2]);
			normal.y += (a[2] - b[2]) * (a[0] + b[0]);
			normal.z += (a[0] - b[0]) * (a[1] + b[1]);
		}
		if (normal.lengthSquared() < 1.0E-12F) {
			normal.set(0.0F, 1.0F, 0.0F);
		}
	}

	private static Identifier texture(Minecraft mc, JsonObject json, String name, int index) throws Exception {
		String source = json.get("source").getAsString();
		byte[] bytes = Base64.getDecoder().decode(source.substring(source.indexOf(',') + 1));
		NativeImage image = NativeImage.read(bytes);
		Identifier id = Frayd.id("dynamic/cosmetics/" + name + "_" + index);
		mc.getTextureManager().register(id, new DynamicTexture(() -> "Frayd cosmetic " + name + " " + index, image));
		return id;
	}

	private static float[] floats(JsonArray array) {
		float[] values = new float[array.size()];
		for (int i = 0; i < values.length; i++) {
			values[i] = array.get(i).getAsFloat();
		}
		return values;
	}

	private record Layer(Identifier texture, boolean emissive, boolean flash, float[] data) {
	}
}
