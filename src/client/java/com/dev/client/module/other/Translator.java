package com.dev.client.module.other;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Util;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Translator {
	record Result(String text, String language, double confidence) {
	}

	private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
	private static final Duration TIMEOUT = Duration.ofSeconds(6);
	private static final long GOOGLE_BACKOFF_MILLIS = 10 * 60 * 1000L;
	private static final int CACHE_SIZE = 256;
	private static final Pattern BING_IG = Pattern.compile("IG:\"([A-F0-9]+)\"");
	private static final Pattern BING_IID = Pattern.compile("data-iid=\"(translator\\.\\d+)\"");
	private static final Pattern BING_TOKEN = Pattern.compile("params_AbusePreventionHelper\\s*=\\s*\\[(\\d+),\"([^\"]+)\",(\\d+)\\]");

	private static final Map<String, Result> CACHE = new LinkedHashMap<>(64, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Result> eldest) {
			return this.size() > CACHE_SIZE;
		}
	};

	private static HttpClient client;
	private static volatile long googleBlockedUntil;
	private static volatile BingSession bing;

	private record BingSession(String ig, String iid, String key, String token, long expires) {
	}

	private Translator() {
	}

	static Result cached(String text, GoogleTranslate.Target target) {
		synchronized (CACHE) {
			return CACHE.get(target.name() + "|" + text);
		}
	}

	static CompletableFuture<Result> translate(String text, GoogleTranslate.Target target) {
		Result hit = cached(text, target);
		if (hit != null) {
			return CompletableFuture.completedFuture(hit);
		}
		return chain(
				() -> Util.getMillis() < googleBlockedUntil ? null : google(text, target),
				() -> googleBackup(text, target),
				() -> bingTranslate(text, target)
		).thenApply(result -> {
			if (result != null) {
				synchronized (CACHE) {
					CACHE.put(target.name() + "|" + text, result);
				}
			}
			return result;
		});
	}

	@SafeVarargs
	private static CompletableFuture<Result> chain(Supplier<CompletableFuture<Result>>... steps) {
		CompletableFuture<Result> future = CompletableFuture.completedFuture(null);
		for (Supplier<CompletableFuture<Result>> step : steps) {
			future = future.thenCompose(previous -> {
				if (previous != null) {
					return CompletableFuture.completedFuture(previous);
				}
				CompletableFuture<Result> next;
				try {
					next = step.get();
				} catch (RuntimeException exception) {
					next = null;
				}
				return next == null ? CompletableFuture.completedFuture(null) : next.exceptionally(error -> null);
			});
		}
		return future;
	}

	private static CompletableFuture<Result> google(String text, GoogleTranslate.Target target) {
		String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&dt=t&tl=" + target.google() + "&q=" + encode(text);
		return get(url).thenApply(response -> {
			if (response.statusCode() == 429 || response.statusCode() == 403) {
				googleBlockedUntil = Util.getMillis() + GOOGLE_BACKOFF_MILLIS;
				return null;
			}
			if (response.statusCode() != 200) {
				return null;
			}
			JsonArray root = JsonParser.parseString(response.body()).getAsJsonArray();
			StringBuilder out = new StringBuilder();
			for (JsonElement part : root.get(0).getAsJsonArray()) {
				JsonElement piece = part.getAsJsonArray().get(0);
				if (piece != null && !piece.isJsonNull()) {
					out.append(piece.getAsString());
				}
			}
			String language = root.size() > 2 && root.get(2).isJsonPrimitive() ? root.get(2).getAsString() : "";
			double confidence = root.size() > 6 && root.get(6).isJsonPrimitive() ? root.get(6).getAsDouble() : -1.0;
			return out.isEmpty() ? null : new Result(out.toString(), language, confidence);
		});
	}

	private static CompletableFuture<Result> googleBackup(String text, GoogleTranslate.Target target) {
		String url = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl=" + target.google() + "&q=" + encode(text);
		return get(url).thenApply(response -> {
			if (response.statusCode() != 200) {
				return null;
			}
			JsonElement first = JsonParser.parseString(response.body()).getAsJsonArray().get(0);
			if (first.isJsonArray()) {
				JsonArray pair = first.getAsJsonArray();
				String language = pair.size() > 1 ? pair.get(1).getAsString() : "";
				return new Result(pair.get(0).getAsString(), language, -1.0);
			}
			return new Result(first.getAsString(), "", -1.0);
		});
	}

	private static CompletableFuture<Result> bingTranslate(String text, GoogleTranslate.Target target) {
		return bingSession().thenCompose(session -> {
			if (session == null) {
				return CompletableFuture.completedFuture(null);
			}
			String form = "fromLang=auto-detect&to=" + encode(target.bing()) + "&text=" + encode(text)
					+ "&token=" + encode(session.token()) + "&key=" + encode(session.key());
			HttpRequest request = HttpRequest.newBuilder(URI.create("https://www.bing.com/ttranslatev3?isVertical=1&IG=" + session.ig() + "&IID=" + session.iid()))
					.timeout(TIMEOUT)
					.header("User-Agent", USER_AGENT)
					.header("Content-Type", "application/x-www-form-urlencoded")
					.POST(HttpRequest.BodyPublishers.ofString(form))
					.build();
			return client().sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(response -> {
				JsonElement root = response.statusCode() == 200 ? JsonParser.parseString(response.body()) : null;
				if (root == null || !root.isJsonArray()) {
					bing = null;
					return null;
				}
				JsonObject entry = root.getAsJsonArray().get(0).getAsJsonObject();
				String translated = entry.getAsJsonArray("translations").get(0).getAsJsonObject().get("text").getAsString();
				JsonObject detected = entry.has("detectedLanguage") ? entry.getAsJsonObject("detectedLanguage") : null;
				String language = detected != null ? detected.get("language").getAsString() : "";
				double confidence = detected != null && detected.has("score") ? detected.get("score").getAsDouble() : -1.0;
				return new Result(translated, language, confidence);
			});
		});
	}

	private static CompletableFuture<BingSession> bingSession() {
		BingSession current = bing;
		if (current != null && Util.getMillis() < current.expires()) {
			return CompletableFuture.completedFuture(current);
		}
		return get("https://www.bing.com/translator").thenApply(response -> {
			if (response.statusCode() != 200) {
				return null;
			}
			String page = response.body();
			Matcher ig = BING_IG.matcher(page);
			Matcher iid = BING_IID.matcher(page);
			Matcher token = BING_TOKEN.matcher(page);
			if (!ig.find() || !iid.find() || !token.find()) {
				return null;
			}
			long lifetime = Math.min(Long.parseLong(token.group(3)), 3_600_000L);
			BingSession session = new BingSession(ig.group(1), iid.group(1), token.group(1), token.group(2), Util.getMillis() + lifetime - 60_000L);
			bing = session;
			return session;
		});
	}

	private static CompletableFuture<HttpResponse<String>> get(String url) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(TIMEOUT)
				.header("User-Agent", USER_AGENT)
				.GET()
				.build();
		return client().sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static synchronized HttpClient client() {
		if (client == null) {
			client = HttpClient.newBuilder()
					.connectTimeout(TIMEOUT)
					.followRedirects(HttpClient.Redirect.NORMAL)
					.cookieHandler(new CookieManager())
					.build();
		}
		return client;
	}
}
