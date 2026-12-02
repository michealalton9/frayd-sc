package com.dev.client.module.render;

import com.dev.Frayd;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class BedrockAnimation {
	private static final Map<Identifier, BedrockAnimation> LOADED = new HashMap<>();

	final float length;
	private final Map<String, Channel> channels;

	private BedrockAnimation(float length, Map<String, Channel> channels) {
		this.length = length;
		this.channels = channels;
	}

	static BedrockAnimation get(Minecraft mc, Identifier source) {
		return LOADED.computeIfAbsent(source, id -> {
			try {
				return load(mc, id);
			} catch (Exception e) {
				Frayd.LOGGER.warn("Could not load the Kill Effects animation {}", id, e);
				return null;
			}
		});
	}

	Vector3f rotation(String bone, float time) {
		return sample(bone + "|rotation", time);
	}

	Vector3f position(String bone, float time) {
		return sample(bone + "|position", time);
	}

	private Vector3f sample(String key, float time) {
		Channel channel = this.channels.get(key);
		return channel == null ? new Vector3f() : channel.sample(time);
	}

	private static BedrockAnimation load(Minecraft mc, Identifier source) throws Exception {
		Optional<Resource> resource = mc.getResourceManager().getResource(source);
		if (resource.isEmpty()) {
			throw new IllegalStateException("missing " + source);
		}
		JsonObject root;
		try (Reader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
			root = JsonParser.parseReader(reader).getAsJsonObject();
		}
		JsonObject animations = root.getAsJsonObject("animations");
		JsonObject animation = animations.entrySet().iterator().next().getValue().getAsJsonObject();
		Map<String, Channel> channels = new HashMap<>();
		float end = 0.0F;
		JsonObject bones = animation.has("bones") ? animation.getAsJsonObject("bones") : new JsonObject();
		for (Map.Entry<String, JsonElement> bone : bones.entrySet()) {
			for (Map.Entry<String, JsonElement> channel : bone.getValue().getAsJsonObject().entrySet()) {
				Channel parsed = channel(channel.getValue());
				channels.put(bone.getKey() + "|" + channel.getKey(), parsed);
				end = Math.max(end, parsed.end());
			}
		}
		float length = animation.has("animation_length") ? animation.get("animation_length").getAsFloat() : end;
		return new BedrockAnimation(length, channels);
	}

	private static Channel channel(JsonElement json) {
		List<Key> keys = new ArrayList<>();
		if (json.isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
				keys.add(key(Float.parseFloat(entry.getKey()), entry.getValue()));
			}
		} else {
			keys.add(key(0.0F, json));
		}
		keys.sort(Comparator.comparingDouble(Key::time));
		return new Channel(keys);
	}

	private static Key key(float time, JsonElement json) {
		if (json.isJsonObject()) {
			JsonObject object = json.getAsJsonObject();
			Vector3f post = object.has("post") ? vector(object.get("post")) : vector(object.get("pre"));
			Vector3f pre = object.has("pre") ? vector(object.get("pre")) : post;
			String mode = object.has("lerp_mode") ? object.get("lerp_mode").getAsString() : "linear";
			return new Key(time, pre, post, mode);
		}
		Vector3f value = vector(json);
		return new Key(time, value, value, "linear");
	}

	private static Vector3f vector(JsonElement json) {
		if (json == null) {
			return new Vector3f();
		}
		if (json.isJsonObject() && json.getAsJsonObject().has("vector")) {
			json = json.getAsJsonObject().get("vector");
		}
		if (!json.isJsonArray()) {
			float value = number(json);
			return new Vector3f(value);
		}
		JsonArray array = json.getAsJsonArray();
		return new Vector3f(number(array.get(0)), number(array.get(1)), number(array.get(2)));
	}

	private static float number(JsonElement json) {
		try {
			return json.getAsFloat();
		} catch (RuntimeException e) {
			return 0.0F;
		}
	}

	private record Key(float time, Vector3f pre, Vector3f post, String mode) {
	}

	private record Channel(List<Key> keys) {
		float end() {
			return this.keys.getLast().time();
		}

		Vector3f sample(float time) {
			Key first = this.keys.getFirst();
			if (time <= first.time()) {
				return new Vector3f(first.pre());
			}
			Key last = this.keys.getLast();
			if (time >= last.time()) {
				return new Vector3f(last.post());
			}
			int i = 0;
			while (this.keys.get(i + 1).time() <= time) {
				i++;
			}
			Key from = this.keys.get(i);
			Key to = this.keys.get(i + 1);
			if ("step".equals(from.mode())) {
				return new Vector3f(from.post());
			}
			float alpha = (time - from.time()) / Math.max(1.0E-6F, to.time() - from.time());
			if ("catmullrom".equals(from.mode()) || "catmullrom".equals(to.mode())) {
				Vector3f before = this.keys.get(Math.max(0, i - 1)).post();
				Vector3f after = this.keys.get(Math.min(this.keys.size() - 1, i + 2)).pre();
				return new Vector3f(
						catmullRom(alpha, before.x, from.post().x, to.pre().x, after.x),
						catmullRom(alpha, before.y, from.post().y, to.pre().y, after.y),
						catmullRom(alpha, before.z, from.post().z, to.pre().z, after.z));
			}
			return new Vector3f(
					Mth.lerp(alpha, from.post().x, to.pre().x),
					Mth.lerp(alpha, from.post().y, to.pre().y),
					Mth.lerp(alpha, from.post().z, to.pre().z));
		}

		private static float catmullRom(float t, float p0, float p1, float p2, float p3) {
			return 0.5F * (2.0F * p1 + (p2 - p0) * t + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * t * t
					+ (3.0F * p1 - p0 - 3.0F * p2 + p3) * t * t * t);
		}
	}
}
