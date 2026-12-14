package com.dev.client.module.render;

import com.mojang.blaze3d.platform.NativeImage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class FullPlayerModel {
	static final int STRIDE = 8;
	private static final float UNIT = 1.0F / 16.0F;
	private static final float FEET = 24.0F;
	private static final float TORSO_HEIGHT = 12.0F;
	private static final float MODEL_HEIGHT = 32.0F;

	enum Part {
		HEAD("head"),
		BODY("torso"),
		RIGHT_ARM("right arm"),
		LEFT_ARM("left arm"),
		RIGHT_LEG("right leg"),
		LEFT_LEG("left leg");

		private final String label;

		Part(String label) {
			this.label = label;
		}
	}

	record Material(Path texture, int color) {
	}

	record Mesh(Part part, Material material, float[] data) {
	}

	final List<Mesh> meshes;
	final Map<Part, float[]> pivots;
	final Map<Path, NativeImage> images;
	final boolean rigged;
	final String summary;

	private FullPlayerModel(List<Mesh> meshes, Map<Part, float[]> pivots, Map<Path, NativeImage> images, boolean rigged, String summary) {
		this.meshes = meshes;
		this.pivots = pivots;
		this.images = images;
		this.rigged = rigged;
		this.summary = summary;
	}

	private static final class Group {
		final String name;
		final Map<String, List<int[]>> faces = new LinkedHashMap<>();
		Part part;
		final float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		final float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

		Group(String name) {
			this.name = name;
		}

		boolean isEmpty() {
			return this.faces.values().stream().allMatch(List::isEmpty);
		}
	}

	static FullPlayerModel load(Path obj) throws IOException {
		List<float[]> positions = new ArrayList<>();
		List<float[]> uvs = new ArrayList<>();
		List<float[]> normals = new ArrayList<>();
		Map<String, Group> groups = new LinkedHashMap<>();
		List<String> libraries = new ArrayList<>();
		Group group = null;
		String material = "";
		for (String raw : Files.readAllLines(obj, StandardCharsets.UTF_8)) {
			String line = raw.strip();
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			String[] tokens = line.split("\\s+");
			switch (tokens[0]) {
				case "v" -> positions.add(new float[] {parse(tokens, 1), parse(tokens, 2), parse(tokens, 3)});
				case "vt" -> uvs.add(new float[] {parse(tokens, 1), tokens.length > 2 ? parse(tokens, 2) : 0.0F});
				case "vn" -> normals.add(new float[] {parse(tokens, 1), parse(tokens, 2), parse(tokens, 3)});
				case "o", "g" -> {
					String name = tokens.length > 1 ? line.substring(tokens[0].length()).strip() : "default";
					group = groups.computeIfAbsent(name, Group::new);
				}
				case "usemtl" -> material = tokens.length > 1 ? line.substring(6).strip() : "";
				case "mtllib" -> libraries.add(line.substring(6).strip());
				case "f" -> {
					if (tokens.length < 4) {
						continue;
					}
					if (group == null) {
						group = groups.computeIfAbsent("default", Group::new);
					}
					int[] face = new int[(tokens.length - 1) * 3];
					for (int i = 1; i < tokens.length; i++) {
						String[] parts = tokens[i].split("/", -1);
						face[(i - 1) * 3] = index(parts[0], positions.size());
						face[(i - 1) * 3 + 1] = parts.length > 1 && !parts[1].isEmpty() ? index(parts[1], uvs.size()) : -1;
						face[(i - 1) * 3 + 2] = parts.length > 2 && !parts[2].isEmpty() ? index(parts[2], normals.size()) : -1;
					}
					group.faces.computeIfAbsent(material, key -> new ArrayList<>()).add(face);
				}
				default -> {
				}
			}
		}
		groups.values().removeIf(Group::isEmpty);
		if (groups.isEmpty() || positions.isEmpty()) {
			throw new IOException("the file has no faces");
		}
		Materials materials = new Materials(obj, libraries);
		for (Group g : groups.values()) {
			g.part = classify(g.name);
			for (List<int[]> faces : g.faces.values()) {
				for (int[] face : faces) {
					for (int i = 0; i < face.length; i += 3) {
						float[] p = positions.get(face[i]);
						for (int axis = 0; axis < 3; axis++) {
							g.min[axis] = Math.min(g.min[axis], p[axis]);
							g.max[axis] = Math.max(g.max[axis], p[axis]);
						}
					}
				}
			}
		}
		inferR6(groups.values());
		Map<Part, float[][]> bounds = new EnumMap<>(Part.class);
		float[] allMin = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		float[] allMax = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (Group g : groups.values()) {
			grow(allMin, allMax, g.min, g.max);
			if (g.part != null) {
				float[][] box = bounds.computeIfAbsent(g.part, key -> new float[][] {
						{Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE}});
				grow(box[0], box[1], g.min, g.max);
			}
		}
		float[][] torso = bounds.get(Part.BODY);
		boolean rigged = torso != null && torso[1][1] - torso[0][1] > 1.0E-4F;
		float scale;
		float feet;
		float centerX;
		float centerZ;
		if (rigged) {
			float torsoHeight = torso[1][1] - torso[0][1];
			scale = TORSO_HEIGHT / torsoHeight;
			float legBottom = Float.MAX_VALUE;
			for (Part leg : new Part[] {Part.LEFT_LEG, Part.RIGHT_LEG}) {
				if (bounds.containsKey(leg)) {
					legBottom = Math.min(legBottom, bounds.get(leg)[0][1]);
				}
			}
			feet = legBottom != Float.MAX_VALUE ? legBottom : torso[0][1] - torsoHeight;
			centerX = (torso[0][0] + torso[1][0]) * 0.5F;
			centerZ = (torso[0][2] + torso[1][2]) * 0.5F;
			for (Group g : groups.values()) {
				if (g.part == null) {
					g.part = (g.min[1] + g.max[1]) * 0.5F > torso[1][1] ? Part.HEAD : Part.BODY;
				}
			}
		} else {
			float height = Math.max(allMax[1] - allMin[1], 1.0E-4F);
			scale = MODEL_HEIGHT / height;
			feet = allMin[1];
			centerX = (allMin[0] + allMax[0]) * 0.5F;
			centerZ = (allMin[2] + allMax[2]) * 0.5F;
			for (Group g : groups.values()) {
				g.part = Part.BODY;
			}
		}
		Converter convert = new Converter(scale, feet, centerX, centerZ);
		Map<Part, float[]> pivots = pivots(groups, convert, rigged, torso);
		List<Mesh> meshes = new ArrayList<>();
		float[] a = new float[3];
		float[] b = new float[3];
		float[] c = new float[3];
		float[] faceNormal = new float[3];
		for (Group g : groups.values()) {
			float[] pivot = pivots.get(g.part);
			for (Map.Entry<String, List<int[]>> entry : g.faces.entrySet()) {
				Material mat = materials.get(entry.getKey());
				FloatList out = new FloatList();
				for (int[] face : entry.getValue()) {
					int corners = face.length / 3;
					for (int i = 1; i + 1 < corners; i++) {
						int[] order = {0, i, i + 1, i + 1};
						convert.point(positions.get(face[0]), a);
						convert.point(positions.get(face[i * 3]), b);
						convert.point(positions.get(face[(i + 1) * 3]), c);
						cross(a, b, c, faceNormal);
						float[][] points = {a, b, c, c};
						for (int k = 0; k < 4; k++) {
							int corner = order[k];
							float[] p = points[k];
							out.add((p[0] - pivot[0]) * UNIT);
							out.add((p[1] - pivot[1]) * UNIT);
							out.add((p[2] - pivot[2]) * UNIT);
							int uv = face[corner * 3 + 1];
							float[] t = uv >= 0 && uv < uvs.size() ? uvs.get(uv) : null;
							out.add(t == null ? 0.0F : t[0]);
							out.add(t == null ? 0.0F : 1.0F - t[1]);
							int n = face[corner * 3 + 2];
							float[] normal = n >= 0 && n < normals.size() ? normals.get(n) : null;
							if (normal == null) {
								out.add(faceNormal[0]);
								out.add(faceNormal[1]);
								out.add(faceNormal[2]);
							} else {
								out.add(-normal[0]);
								out.add(-normal[1]);
								out.add(normal[2]);
							}
						}
					}
				}
				if (out.size() > 0) {
					meshes.add(new Mesh(g.part, mat, out.toArray()));
				}
			}
		}
		Map<Path, NativeImage> images = new HashMap<>();
		try {
			for (Mesh mesh : meshes) {
				Path texture = mesh.material().texture();
				if (texture != null && !images.containsKey(texture)) {
					try (InputStream in = Files.newInputStream(texture)) {
						images.put(texture, NativeImage.read(in));
					}
				}
			}
		} catch (IOException | RuntimeException e) {
			images.values().forEach(NativeImage::close);
			throw e;
		}
		return new FullPlayerModel(meshes, pivots, images, rigged, summary(bounds.keySet(), rigged));
	}

	private static String summary(java.util.Set<Part> found, boolean rigged) {
		if (!rigged) {
			return "no R6 parts found, so the whole model moves with your body";
		}
		List<String> names = new ArrayList<>();
		for (Part part : Part.values()) {
			if (found.contains(part)) {
				names.add(part.label);
			}
		}
		return "R6 parts: " + String.join(", ", names);
	}

	private static Map<Part, float[]> pivots(Map<String, Group> groups, Converter convert, boolean rigged, float[][] torso) {
		Map<Part, float[]> pivots = new EnumMap<>(Part.class);
		if (!rigged) {
			for (Part part : Part.values()) {
				pivots.put(part, new float[3]);
			}
			return pivots;
		}
		float[] neck = new float[3];
		convert.point(new float[] {(torso[0][0] + torso[1][0]) * 0.5F, torso[1][1], (torso[0][2] + torso[1][2]) * 0.5F}, neck);
		pivots.put(Part.BODY, neck);
		pivots.put(Part.HEAD, neck);
		Map<Part, float[][]> model = new EnumMap<>(Part.class);
		float[] lo = new float[3];
		float[] hi = new float[3];
		for (Group g : groups.values()) {
			if (g.part == Part.HEAD || g.part == Part.BODY) {
				continue;
			}
			convert.point(g.min, lo);
			convert.point(g.max, hi);
			float[][] box = model.computeIfAbsent(g.part, key -> new float[][] {
					{Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE}});
			for (int axis = 0; axis < 3; axis++) {
				box[0][axis] = Math.min(box[0][axis], Math.min(lo[axis], hi[axis]));
				box[1][axis] = Math.max(box[1][axis], Math.max(lo[axis], hi[axis]));
			}
		}
		for (Part part : Part.values()) {
			if (pivots.containsKey(part)) {
				continue;
			}
			float[][] box = model.get(part);
			if (box == null) {
				pivots.put(part, neck.clone());
				continue;
			}
			float x = (box[0][0] + box[1][0]) * 0.5F;
			float z = (box[0][2] + box[1][2]) * 0.5F;
			boolean arm = part == Part.RIGHT_ARM || part == Part.LEFT_ARM;
			float y = arm ? box[0][1] + (box[1][1] - box[0][1]) / 6.0F : box[0][1];
			pivots.put(part, new float[] {x, y, z});
		}
		return pivots;
	}

	private static void inferR6(java.util.Collection<Group> groups) {
		if (groups.stream().anyMatch(g -> g.part == Part.BODY)) {
			return;
		}
		List<Group> free = groups.stream().filter(g -> g.part == null).toList();
		for (Group torso : free) {
			float w = torso.max[0] - torso.min[0];
			float h = torso.max[1] - torso.min[1];
			float d = torso.max[2] - torso.min[2];
			float slack = 0.15F * w;
			if (w <= 1.0E-4F || !near(h, w, slack) || !near(d, w * 0.5F, slack)) {
				continue;
			}
			Map<Part, Group> limbs = new EnumMap<>(Part.class);
			for (Group g : free) {
				if (g == torso || !near(g.max[0] - g.min[0], w * 0.5F, slack) || !near(g.max[1] - g.min[1], h, 0.15F * h)
						|| !near(g.max[2] - g.min[2], d, slack) || !near(center(g, 2), center(torso, 2), slack)) {
					continue;
				}
				float dx = center(g, 0) - center(torso, 0);
				float dy = center(g, 1) - center(torso, 1);
				Part part = null;
				if (near(dy, 0.0F, 0.15F * h)) {
					part = near(dx, 0.75F * w, slack) ? Part.RIGHT_ARM : near(dx, -0.75F * w, slack) ? Part.LEFT_ARM : null;
				} else if (near(dy, -h, 0.15F * h)) {
					part = near(dx, 0.25F * w, slack) ? Part.RIGHT_LEG : near(dx, -0.25F * w, slack) ? Part.LEFT_LEG : null;
				}
				if (part != null) {
					limbs.putIfAbsent(part, g);
				}
			}
			if (limbs.size() >= 2) {
				torso.part = Part.BODY;
				limbs.forEach((part, g) -> g.part = part);
				return;
			}
		}
	}

	private static float center(Group group, int axis) {
		return (group.min[axis] + group.max[axis]) * 0.5F;
	}

	private static boolean near(float value, float target, float slack) {
		return Math.abs(value - target) <= slack;
	}

	static Part classify(String name) {
		String key = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		boolean left = key.contains("left") || key.equals("larm") || key.equals("lleg");
		boolean right = key.contains("right") || key.equals("rarm") || key.equals("rleg");
		if (key.contains("arm") || key.contains("hand")) {
			return right ? Part.RIGHT_ARM : left ? Part.LEFT_ARM : null;
		}
		if (key.contains("leg") || key.contains("foot")) {
			return right ? Part.RIGHT_LEG : left ? Part.LEFT_LEG : null;
		}
		if (key.equals("head")) {
			return Part.HEAD;
		}
		if (key.contains("torso") || key.equals("body") || key.equals("chest")) {
			return Part.BODY;
		}
		return null;
	}

	private static final class Materials {
		private final Path folder;
		private final String stem;
		private final Map<String, Path> mtlTextures = new HashMap<>();
		private final Map<String, Integer> mtlColors = new HashMap<>();
		private final Map<String, Material> resolved = new HashMap<>();

		Materials(Path obj, List<String> libraries) throws IOException {
			this.folder = obj.getParent();
			this.stem = stem(obj.getFileName().toString());
			if (libraries.isEmpty()) {
				libraries = List.of(this.stem + ".mtl");
			}
			for (String library : libraries) {
				Path file = this.folder.resolve(library);
				if (Files.isRegularFile(file)) {
					read(file);
				}
			}
		}

		private void read(Path file) throws IOException {
			String name = null;
			for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				String line = raw.strip();
				String[] tokens = line.split("\\s+");
				if (tokens[0].equals("newmtl")) {
					name = line.substring(6).strip();
				} else if (name == null) {
					continue;
				} else if (tokens[0].equals("map_Kd") && tokens.length > 1) {
					String path = (tokens[1].startsWith("-") ? tokens[tokens.length - 1] : line.substring(6).strip()).replace('\\', '/');
					Path candidate = this.folder.resolve(path);
					if (!Files.isRegularFile(candidate)) {
						candidate = this.folder.resolve(path.substring(path.lastIndexOf('/') + 1));
					}
					if (Files.isRegularFile(candidate)) {
						this.mtlTextures.put(name, candidate);
					}
				} else if (tokens[0].equals("Kd") && tokens.length > 3) {
					int r = Math.round(Math.clamp(parse(tokens, 1), 0.0F, 1.0F) * 255.0F);
					int g = Math.round(Math.clamp(parse(tokens, 2), 0.0F, 1.0F) * 255.0F);
					int b = Math.round(Math.clamp(parse(tokens, 3), 0.0F, 1.0F) * 255.0F);
					this.mtlColors.put(name, 0xFF000000 | r << 16 | g << 8 | b);
				}
			}
		}

		Material get(String name) {
			return this.resolved.computeIfAbsent(name, this::resolve);
		}

		private Material resolve(String name) {
			Path texture = this.mtlTextures.get(name);
			if (texture == null && !name.isEmpty()) {
				texture = png(this.stem + "_" + name);
			}
			if (texture == null && !name.isEmpty()) {
				texture = png(name);
			}
			if (texture == null) {
				texture = png(this.stem);
			}
			return texture != null ? new Material(texture, -1) : new Material(null, this.mtlColors.getOrDefault(name, -1));
		}

		private Path png(String base) {
			for (String extension : new String[] {".png", ".PNG"}) {
				Path candidate = this.folder.resolve(base + extension);
				if (Files.isRegularFile(candidate)) {
					return candidate;
				}
			}
			return null;
		}
	}

	static String stem(String file) {
		int dot = file.lastIndexOf('.');
		return dot > 0 ? file.substring(0, dot) : file;
	}

	private static int index(String token, int count) {
		int value = Integer.parseInt(token);
		return value < 0 ? count + value : value - 1;
	}

	private static float parse(String[] tokens, int index) {
		return index < tokens.length ? Float.parseFloat(tokens[index]) : 0.0F;
	}

	private static void grow(float[] min, float[] max, float[] otherMin, float[] otherMax) {
		for (int axis = 0; axis < 3; axis++) {
			min[axis] = Math.min(min[axis], otherMin[axis]);
			max[axis] = Math.max(max[axis], otherMax[axis]);
		}
	}

	private static void cross(float[] a, float[] b, float[] c, float[] out) {
		float ux = b[0] - a[0];
		float uy = b[1] - a[1];
		float uz = b[2] - a[2];
		float vx = c[0] - a[0];
		float vy = c[1] - a[1];
		float vz = c[2] - a[2];
		out[0] = uy * vz - uz * vy;
		out[1] = uz * vx - ux * vz;
		out[2] = ux * vy - uy * vx;
		float length = (float) Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]);
		if (length < 1.0E-12F) {
			out[0] = 0.0F;
			out[1] = -1.0F;
			out[2] = 0.0F;
		} else {
			out[0] /= length;
			out[1] /= length;
			out[2] /= length;
		}
	}

	private record Converter(float scale, float feet, float centerX, float centerZ) {
		void point(float[] in, float[] out) {
			out[0] = -(in[0] - this.centerX) * this.scale;
			out[1] = FEET - (in[1] - this.feet) * this.scale;
			out[2] = (in[2] - this.centerZ) * this.scale;
		}
	}

	private static final class FloatList {
		private float[] values = new float[1024];
		private int size;

		void add(float value) {
			if (this.size == this.values.length) {
				this.values = java.util.Arrays.copyOf(this.values, this.size * 2);
			}
			this.values[this.size++] = value;
		}

		int size() {
			return this.size;
		}

		float[] toArray() {
			return java.util.Arrays.copyOf(this.values, this.size);
		}
	}
}
