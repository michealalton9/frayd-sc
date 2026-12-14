package com.dev.client.command;

import com.dev.client.FraydClient;
import com.dev.client.hud.HudSettings;
import com.dev.client.module.ToggleNotifications;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WebSearch {
	private static final String MINECRAFT_WIKI = "https://minecraft.wiki/api.php?action=query&format=json&formatversion=2&redirects=1"
			+ "&prop=extracts%7Cinfo%7Cpageprops&ppprop=disambiguation&exintro=1&explaintext=1&inprop=url"
			+ "&generator=search&gsrwhat=nearmatch&gsrlimit=1&gsrsearch=";
	private static final String WOLFRAM = "https://api.wolframalpha.com/v1/result?appid=";
	private static final String WOLFRAM_PAGE = "https://www.wolframalpha.com/input?i=";
	private static final String INSTANT_ANSWER = "https://api.duckduckgo.com/?format=json&no_html=1&skip_disambig=1&q=";
	private static final String RESULTS_PAGE = "https://html.duckduckgo.com/html/?q=";
	private static final String BROWSER_SEARCH = "https://duckduckgo.com/?q=";
	private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
	private static final Duration TIMEOUT = Duration.ofSeconds(8);
	private static final String CLICK_HERE = "Click Here";
	private static final String CUT = "..";
	private static final int MESSAGE_LIMIT = 256;
	private static final int WORD_BREAK = 24;
	private static final int CANDIDATES = 6;
	private static final int SHORT_QUERY_WORDS = 2;
	private static final String BLOCKED = "DuckDuckGo blocked the search for now. Try again in a minute.";
	private static final Set<String> WEAK_HOSTS = Set.of("youtube.com", "youtu.be", "tiktok.com", "vimeo.com", "twitch.tv",
			"instagram.com", "facebook.com", "x.com", "twitter.com", "pinterest.com", "dailymotion.com");

	private static final Pattern WIKI_LEAD = Pattern.compile("^(how\\s+(do|can|would|should)\\s+(i|you|we)\\s+|how\\s+to\\s+|what\\s*['’]?\\s*s\\s+"
			+ "|what\\s+(is|are|does|do)\\s+|where\\s+(is|are|do\\s+(i|you)|can\\s+(i|you))\\s+|where\\s+to\\s+|tell\\s+me\\s+about\\s+"
			+ "|(craft|make|build|get|find|use|obtain|breed|tame|summon|spawn|kill|beat|defeat|enchant|brew|grow|farm)\\s+|(a|an|the)\\s+"
			+ "|in\\s+minecraft\\s+|minecraft\\s+)");
	private static final Pattern WIKI_TAIL = Pattern.compile("(\\s+(in\\s+)?(minecraft|mc)|\\s+(crafting\\s+)?recipe|\\s+(do|does|work|works|mean|for))$");
	private static final Pattern QUESTION = Pattern.compile("\\?|\\b(how|what|why|when|where|who|which|convert|distance|population|time|weather)\\b");
	private static final Pattern TITLE = Pattern.compile("<a([^>]*class=\"result__a\"[^>]*)>(.*?)</a>", Pattern.DOTALL);
	private static final Pattern SNIPPET = Pattern.compile("<(a|div)[^>]*class=\"result__snippet\"[^>]*>(.*?)</\\1>", Pattern.DOTALL);
	private static final Pattern HREF = Pattern.compile("href=\"([^\"]*)\"");
	private static final Pattern TAG = Pattern.compile("<[^>]+>");
	private static final Pattern ENTITY = Pattern.compile("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);");
	private static final Pattern LINK = Pattern.compile("https?://|www\\.|\\.com/");

	private static final AtomicBoolean BUSY = new AtomicBoolean();
	private static volatile boolean wolframRejected;
	private static HttpClient client;

	private WebSearch() {
	}

	public static int run(String query) {
		String trimmed = query.strip();
		if (trimmed.isEmpty()) {
			ToggleNotifications.info("Usage: /Search-Web <search>");
			return 0;
		}
		String math = MathAnswer.solve(trimmed);
		if (math != null) {
			show(Minecraft.getInstance(), trimmed, new Result("", math, ""));
			return 1;
		}
		if (!BUSY.compareAndSet(false, true)) {
			ToggleNotifications.info("Still searching, give it a second.");
			return 0;
		}
		wolframRejected = false;
		String key = HudSettings.WOLFRAM_KEY.get().strip();
		List<Supplier<CompletableFuture<Outcome>>> steps = new ArrayList<>();
		steps.add(() -> minecraftWiki(trimmed));
		boolean wolframFirst = !isShort(trimmed);
		if (wolframFirst && !key.isEmpty()) {
			steps.add(() -> wolfram(key, trimmed));
		}
		steps.add(() -> instantAnswer(trimmed));
		if (!wolframFirst && !key.isEmpty()) {
			steps.add(() -> wolfram(key, trimmed));
		}
		steps.add(() -> resultsPage(trimmed));
		chain(steps, 0).whenComplete((outcome, error) -> {
			BUSY.set(false);
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> {
				if (!FraydClient.isRunning() || mc.player == null) {
					return;
				}
				if (wolframRejected) {
					ToggleNotifications.info("Wolfram|Alpha rejected your key. Check it in ClickGui > Client > Search.");
				}
				if (outcome == null || outcome.result() == null && outcome.error() == null) {
					ToggleNotifications.info("No results for \"" + trimmed + "\".");
				} else if (outcome.error() != null) {
					ToggleNotifications.info(outcome.error());
				} else {
					show(mc, trimmed, outcome.result());
				}
			});
		});
		return 1;
	}

	private static CompletableFuture<Outcome> chain(List<Supplier<CompletableFuture<Outcome>>> steps, int index) {
		if (index >= steps.size()) {
			return CompletableFuture.completedFuture(null);
		}
		return steps.get(index).get()
				.handle((outcome, error) -> outcome)
				.thenCompose(outcome -> outcome != null ? CompletableFuture.completedFuture(outcome) : chain(steps, index + 1));
	}

	private static boolean isShort(String query) {
		return query.split("\\s+").length <= SHORT_QUERY_WORDS && !QUESTION.matcher(query.toLowerCase(Locale.ROOT)).find();
	}

	private static CompletableFuture<Outcome> minecraftWiki(String query) {
		String term = wikiTerm(query);
		if (term.isEmpty()) {
			return CompletableFuture.completedFuture(null);
		}
		return fetch(MINECRAFT_WIKI + encode(term)).thenApply(response -> {
			if (response.statusCode() != 200) {
				return null;
			}
			JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
			JsonObject found = root.getAsJsonObject("query");
			JsonArray pages = found == null ? null : found.getAsJsonArray("pages");
			if (pages == null || pages.isEmpty()) {
				return null;
			}
			JsonObject page = pages.get(0).getAsJsonObject();
			JsonObject props = page.getAsJsonObject("pageprops");
			String extract = clean(string(page, "extract"));
			if (props != null && props.has("disambiguation") || extract.isEmpty() || extract.contains("may refer to")) {
				return null;
			}
			return new Outcome(new Result(string(page, "title"), extract, string(page, "fullurl")), null);
		});
	}

	static String wikiTerm(String query) {
		String term = query.toLowerCase(Locale.ROOT).replaceAll("[?!.]+$", "").replaceAll("\\s+", " ").strip();
		String previous;
		do {
			previous = term;
			term = WIKI_LEAD.matcher(term).replaceFirst("").strip();
			term = WIKI_TAIL.matcher(term).replaceFirst("").strip();
		} while (!term.equals(previous));
		return term;
	}

	private static CompletableFuture<Outcome> wolfram(String key, String query) {
		return fetch(WOLFRAM + encode(key) + "&i=" + encode(query)).thenApply(response -> {
			if (response.statusCode() == 403) {
				wolframRejected = true;
				return null;
			}
			String answer = response.statusCode() == 200 ? clean(response.body()) : "";
			return answer.isEmpty() ? null : new Outcome(new Result("Wolfram|Alpha", answer, WOLFRAM_PAGE + encode(query)), null);
		});
	}

	private static CompletableFuture<Outcome> instantAnswer(String query) {
		return fetch(INSTANT_ANSWER + encode(query)).thenApply(response -> {
			Result result = response.statusCode() == 200 ? instant(response.body()) : null;
			return result == null ? null : new Outcome(result, null);
		});
	}

	private static CompletableFuture<Outcome> resultsPage(String query) {
		return fetch(RESULTS_PAGE + encode(query))
				.thenApply(WebSearch::results)
				.exceptionally(error -> new Outcome(null, "Search failed: couldn't reach DuckDuckGo."));
	}

	private static CompletableFuture<HttpResponse<String>> fetch(String url) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.timeout(TIMEOUT)
				.header("User-Agent", USER_AGENT)
				.GET()
				.build();
		return client().sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private static Result instant(String json) {
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			String heading = clean(string(root, "Heading"));
			String answer = clean(string(root, "Answer"));
			if (!answer.isEmpty()) {
				return new Result(heading, answer, "");
			}
			String abstractText = clean(string(root, "AbstractText"));
			if (!abstractText.isEmpty()) {
				return new Result(heading, abstractText, string(root, "AbstractURL"));
			}
			String definition = clean(string(root, "Definition"));
			if (!definition.isEmpty()) {
				return new Result(heading, definition, string(root, "DefinitionURL"));
			}
		} catch (RuntimeException ignored) {
		}
		return null;
	}

	private static String string(JsonObject object, String key) {
		JsonElement element = object.get(key);
		return element != null && element.isJsonPrimitive() ? element.getAsString() : "";
	}

	private static Outcome results(HttpResponse<String> response) {
		if (response.statusCode() != 200) {
			return new Outcome(null, BLOCKED);
		}
		List<Result> found = parse(response.body());
		if (found.isEmpty()) {
			return response.body().contains("anomaly") ? new Outcome(null, BLOCKED) : null;
		}
		return new Outcome(best(found), null);
	}

	private static List<Result> parse(String html) {
		List<Result> found = new ArrayList<>();
		Matcher title = TITLE.matcher(html);
		while (found.size() < CANDIDATES && title.find()) {
			String name = title.group(2);
			int end = title.end();
			Matcher href = HREF.matcher(title.group(1));
			String url = href.find() ? resultUrl(decode(href.group(1))) : "";
			if (url.isEmpty() || isAd(url)) {
				continue;
			}
			Matcher following = TITLE.matcher(html);
			int next = following.find(end) ? following.start() : html.length();
			Matcher snippet = SNIPPET.matcher(html).region(end, next);
			found.add(new Result(clean(name), snippet.find() ? clean(snippet.group(2)) : "", url));
		}
		return found;
	}

	private static Result best(List<Result> found) {
		for (Result result : found) {
			if (readable(result) && !weakHost(result.url())) {
				return result;
			}
		}
		for (Result result : found) {
			if (readable(result)) {
				return result;
			}
		}
		return found.getFirst();
	}

	private static boolean readable(Result result) {
		if (result.text().isEmpty()) {
			return false;
		}
		Matcher links = LINK.matcher(result.text());
		int count = 0;
		while (links.find()) {
			count++;
		}
		return count < 2;
	}

	private static boolean weakHost(String url) {
		try {
			String host = URI.create(url).getHost();
			if (host == null) {
				return false;
			}
			host = host.toLowerCase(Locale.ROOT);
			for (String weak : WEAK_HOSTS) {
				if (host.equals(weak) || host.endsWith("." + weak)) {
					return true;
				}
			}
		} catch (IllegalArgumentException ignored) {
		}
		return false;
	}

	private static void show(Minecraft mc, String query, Result result) {
		MutableComponent prefix = ToggleNotifications.prefix();
		MutableComponent link = Component.literal(CLICK_HERE).withStyle(style -> style
				.withColor(ChatFormatting.AQUA)
				.withUnderlined(true)
				.withClickEvent(new ClickEvent.OpenUrl(URI.create(BROWSER_SEARCH + encode(query))))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Search \"" + query + "\" in your browser"))));
		String text = result.text().isEmpty() ? result.title() : result.text();
		int room = MESSAGE_LIMIT - prefix.getString().length() - 1 - CLICK_HERE.length();
		text = fit(text, room);
		MutableComponent answer = Component.literal(text);
		if (!result.title().isEmpty() || !result.url().isEmpty()) {
			MutableComponent hover = Component.literal(result.title().isEmpty() ? query : result.title()).withStyle(ChatFormatting.BOLD);
			if (!result.text().isEmpty()) {
				hover.append(Component.literal("\n" + result.text()).withStyle(style -> style.withBold(false)));
			}
			if (!result.url().isEmpty()) {
				hover.append(Component.literal("\n" + result.url()).withStyle(style -> style.withBold(false).withColor(ChatFormatting.GRAY)));
			}
			answer.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover)).withClickEvent(openUrl(result.url())));
		}
		mc.gui.getChat().addMessage(prefix.append(answer).append(Component.literal(" ")).append(link));
	}

	static String fit(String text, int room) {
		if (text.length() <= room) {
			return text;
		}
		int end = Math.max(0, room - CUT.length());
		if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
			end--;
		}
		String cut = text.substring(0, end);
		int space = cut.lastIndexOf(' ');
		if (space > 0 && cut.length() - space <= WORD_BREAK) {
			cut = cut.substring(0, space);
		}
		return cut.stripTrailing().replaceAll("[\\s,;:.\\-]+$", "") + CUT;
	}

	private static ClickEvent openUrl(String url) {
		if (url.isEmpty()) {
			return null;
		}
		try {
			return new ClickEvent.OpenUrl(URI.create(url));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static String resultUrl(String href) {
		String url = href.startsWith("//") ? "https:" + href : href;
		int start = url.indexOf("uddg=");
		if (start >= 0) {
			int end = url.indexOf('&', start);
			url = URLDecoder.decode(url.substring(start + 5, end < 0 ? url.length() : end), StandardCharsets.UTF_8);
		}
		return url.startsWith("http://") || url.startsWith("https://") ? url : "";
	}

	private static boolean isAd(String url) {
		return url.contains("duckduckgo.com/y.js") || url.contains("ad_domain=") || url.contains("bing.com/aclick");
	}

	private static String clean(String html) {
		return decode(TAG.matcher(html).replaceAll("")).replaceAll("\\p{Cf}", "").replaceAll("\\s+", " ").strip();
	}

	private static String decode(String text) {
		Matcher entity = ENTITY.matcher(text);
		StringBuilder out = new StringBuilder();
		while (entity.find()) {
			entity.appendReplacement(out, Matcher.quoteReplacement(entity(entity.group(1), entity.group())));
		}
		entity.appendTail(out);
		return out.toString();
	}

	private static String entity(String name, String original) {
		try {
			if (name.startsWith("#x") || name.startsWith("#X")) {
				return Character.toString(Integer.parseInt(name.substring(2), 16));
			}
			if (name.startsWith("#")) {
				return Character.toString(Integer.parseInt(name.substring(1)));
			}
		} catch (IllegalArgumentException e) {
			return original;
		}
		return switch (name) {
			case "amp" -> "&";
			case "lt" -> "<";
			case "gt" -> ">";
			case "quot" -> "\"";
			case "apos" -> "'";
			case "nbsp" -> " ";
			default -> original;
		};
	}

	private static String encode(String text) {
		return URLEncoder.encode(text, StandardCharsets.UTF_8);
	}

	private static synchronized HttpClient client() {
		if (client == null) {
			client = HttpClient.newBuilder()
					.connectTimeout(TIMEOUT)
					.followRedirects(HttpClient.Redirect.NORMAL)
					.build();
		}
		return client;
	}

	private record Result(String title, String text, String url) {
	}

	private record Outcome(Result result, String error) {
	}
}
