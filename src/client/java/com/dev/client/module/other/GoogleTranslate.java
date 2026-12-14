package com.dev.client.module.other;

import com.dev.client.FraydClient;
import com.dev.client.module.Category;
import com.dev.client.module.Module;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.NumberSetting;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GoogleTranslate extends Module {
	public enum Target {
		ENGLISH("English", "en", "en"),
		SPANISH("Spanish", "es", "es"),
		FRENCH("French", "fr", "fr"),
		GERMAN("German", "de", "de"),
		PORTUGUESE("Portuguese", "pt", "pt"),
		ITALIAN("Italian", "it", "it"),
		DUTCH("Dutch", "nl", "nl"),
		POLISH("Polish", "pl", "pl"),
		RUSSIAN("Russian", "ru", "ru"),
		UKRAINIAN("Ukrainian", "uk", "uk"),
		TURKISH("Turkish", "tr", "tr"),
		ARABIC("Arabic", "ar", "ar"),
		CHINESE("Chinese", "zh-CN", "zh-Hans"),
		JAPANESE("Japanese", "ja", "ja"),
		KOREAN("Korean", "ko", "ko");

		private final String label;
		private final String google;
		private final String bing;

		Target(String label, String google, String bing) {
			this.label = label;
			this.google = google;
			this.bing = bing;
		}

		String google() {
			return this.google;
		}

		String bing() {
			return this.bing;
		}

		boolean matches(String language) {
			return base(language).equals(base(this.google));
		}

		private static String base(String language) {
			int dash = language.indexOf('-');
			return (dash < 0 ? language : language.substring(0, dash)).toLowerCase(Locale.ROOT);
		}

		@Override
		public String toString() {
			return this.label;
		}
	}

	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String MARK = "文A ";
	private static final double SURE_CONFIDENCE = 0.8;
	private static final int SHORT_WORDS = 2;
	private static final Pattern PREFIX = Pattern.compile("^(.{1,64}?(?:>> |> |» |: |→ |➥ |\\| ))");
	private static final Set<String> COMMON = new HashSet<>(Arrays.asList((
			"a about after again all also am an and any anyone are around as ask at away back bad base be because been before being best "
					+ "better big bit both but buy by can cant can't come coming could day did didnt didn't do does doesnt doesn't doing done dont don't down "
					+ "each else even ever every everyone fight find first for free friend friends from front fun game get gets getting give go goes going gone "
					+ "good got great guys had has have havent haven't he hello help her here hey hi him his home how i i'd i'll i'm im if in into is isnt "
					+ "isn't it it's its just keep kill killed know last leave let lets let's like little long look lost lot love made make man many may me "
					+ "mine more most much must my need never new next nice no not now of off oh ok okay on one only or other our out over people play "
					+ "please really right said same say see server she should so some someone something soon sorry still stop sure take talk tell than "
					+ "thank thanks that that's the their them then there they thing things think this those though time to today too trade try two up "
					+ "us use very wait want wanna was way we well went were what what's when where which who why will with without wont won't would "
					+ "yeah yes yet you you're your yours "
					+ "afk bro bruh btw dm gg gl idk ig imo irl lmao lol nvm omg pls plz rn smh tbh thx ty u ur wb wtf xd ya yea yo "
					+ "wyd wdym hbu wbu hru wsp sup ikr ily ngl fr ofc tho cya ttyl gn gm np k kk mb ez sus lmk hmu jk istg tf ye yep yup nah "
					+ "nope bet frfr fax lowkey highkey deadass oop oof rip pog poggers lmfao rofl stfu gtg brb ok ty tysm ayo "
					+ "aight alr ard aye ah ahh ahhh aw aww awww bc bcuz cuz cos coz becuz bday bff bffr bout brah bru bruv bra bud "
					+ "chill cringe da dam damn dang dat dats dawg dem dey dis dnt doe dude dw dunno ehh eh fam fml fs fyi g gimme "
					+ "goat goated gonna gotta gotcha gud gz haha hah hahah hahaha hehe heh hmm hmmm hm huh hella hru ic idc idgaf "
					+ "idek iirc ik ilysm imma ima ion irl iykyk jeez js k kinda kys l lil lit lmaoo lmaooo lmk lmfaooo lol lolol "
					+ "lool loll luv m8 mad mid meh mhm mk mm mmm moots naw nm noob nub nooo noo nvm obv obvi og omfg omw ong onb "
					+ "op pfft plsss plss pp prolly ppl peeps pvp pve qt ratio ree rlly rly sec sksksk smth sm srs srsly sry "
					+ "stan sumn sus sussy tbf tf thru thx tmr tmrw tn ty tyy u2 uhh uh um umm ur urs uwu ya yall y'all yah yea "
					+ "yeh yh yk yw ywa w wat wut wym wtv whatev whatevs wanna wassup wazzup wbu wc woah whoa wow wsg xd xdd xp "
					+ "yikes yolo zzz 2 4 gtfo lfg lets ggs ggwp wp ez gl hf glhf noob tryhard toxic lag lagging laggy tps fps "
					+ "ping op nerf buff spawn tp tpa tpaccept sethome home base nether end ender pearl elytra diamond netherite "
					+ "mace totem pot pots crystal anchor kit ffa duel duels bedwars skywars smp pvp clutch combo crit crits huss"
	).split(" ")));

	private final EnumSetting<Target> target = register(new EnumSetting<>("Target Language", Target.ENGLISH));
	private final BooleanSetting serverMessages = register(new BooleanSetting("Translate Server Messages", true));
	private final NumberSetting minLength = register(new NumberSetting("Min Length", 3, 1, 20, 1, " letters"));
	private final NumberSetting maxWait = register(new NumberSetting("Max Wait", 2, 0.5, 5, 0.5, " s"));

	private final Deque<Pending> queue = new ArrayDeque<>();

	private static final class Pending {
		final Component original;
		final long deadline;
		Component shown;

		Pending(Component original, long deadline) {
			this.original = original;
			this.deadline = deadline;
		}
	}

	private record Segment(Style style, String text) {
	}

	private record Split(List<Segment> prefix, Style bodyStyle, String body, String plain) {
	}

	public GoogleTranslate() {
		super("Google Translate", Category.CLIENT, "Translates incoming chat into your language, replacing each foreign message with a translation marked 文A.");
	}

	@Override
	protected void onDisable() {
		while (!this.queue.isEmpty()) {
			Pending pending = this.queue.poll();
			show(pending.shown != null ? pending.shown : pending.original);
		}
	}

	public boolean allowChat(Component message, PlayerChatMessage signed, GameProfile sender) {
		if (!isEnabled()) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean own = sender != null && mc.player != null && sender.id().equals(mc.player.getUUID());
		String body = signed != null ? signed.signedContent() : null;
		return handle(message, own ? null : split(message, body));
	}

	public boolean allowGame(Component message, boolean overlay) {
		if (!isEnabled() || overlay) {
			return true;
		}
		Split split = this.serverMessages.get() ? split(message, null) : null;
		if (split != null && mentionsSelf(split)) {
			split = null;
		}
		return handle(message, split);
	}

	public void tick() {
		flush();
	}

	public void reset() {
		this.queue.clear();
	}

	private boolean handle(Component message, Split split) {
		boolean translate = split != null && needsTranslation(split.body());
		if (!translate && this.queue.isEmpty()) {
			return true;
		}
		Pending pending = new Pending(message, Util.getMillis() + Math.round(this.maxWait.get() * 1000));
		this.queue.add(pending);
		if (!translate) {
			pending.shown = message;
			flush();
			return false;
		}
		Target to = this.target.get();
		Translator.Result hit = Translator.cached(split.body(), to);
		if (hit != null) {
			pending.shown = build(message, split, hit, to);
			flush();
			return false;
		}
		Translator.translate(split.body(), to).whenComplete((result, error) -> Minecraft.getInstance().execute(() -> {
			if (!FraydClient.isRunning() || !this.queue.contains(pending)) {
				return;
			}
			pending.shown = result == null ? message : build(message, split, result, to);
			flush();
		}));
		return false;
	}

	private void flush() {
		long now = Util.getMillis();
		while (!this.queue.isEmpty()) {
			Pending head = this.queue.peek();
			if (head.shown == null && now < head.deadline) {
				return;
			}
			this.queue.poll();
			show(head.shown != null ? head.shown : head.original);
		}
	}

	private static void show(Component message) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui != null) {
			mc.gui.getChat().addMessage(message);
		}
	}

	private Component build(Component original, Split split, Translator.Result result, Target to) {
		if (result.language().isEmpty() || to.matches(result.language()) || result.text().strip().equalsIgnoreCase(split.body().strip())) {
			return original;
		}
		if (unsure(split.body(), result)) {
			return original;
		}
		LOGGER.info("[Frayd Translate] ({}) {}", result.language(), split.plain());
		String from = Locale.forLanguageTag(result.language()).getDisplayLanguage(Locale.ENGLISH);
		MutableComponent mark = Component.literal(MARK).withStyle(style -> style.withColor(ChatFormatting.GRAY)
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Translated from " + (from.isEmpty() ? result.language() : from)))));
		MutableComponent out = Component.empty().append(mark);
		for (Segment segment : split.prefix()) {
			out.append(Component.literal(segment.text()).setStyle(segment.style()));
		}
		out.append(Component.literal(result.text()).setStyle(split.bodyStyle()));
		return out;
	}

	private static boolean unsure(String body, Translator.Result result) {
		for (int i = 0; i < body.length(); i++) {
			char c = body.charAt(i);
			if (c > 127 && Character.isLetter(c)) {
				return false;
			}
		}
		if (result.confidence() >= 0.0) {
			return result.confidence() < SURE_CONFIDENCE;
		}
		return body.strip().split("\\s+").length <= SHORT_WORDS;
	}

	private boolean needsTranslation(String body) {
		int letters = 0;
		for (int i = 0; i < body.length(); i++) {
			if (Character.isLetter(body.charAt(i))) {
				letters++;
			}
		}
		if (letters < this.minLength.get()) {
			return false;
		}
		return !(this.target.get() == Target.ENGLISH && obviouslyEnglish(body));
	}

	private static boolean obviouslyEnglish(String body) {
		for (int i = 0; i < body.length(); i++) {
			char c = body.charAt(i);
			if (c > 127 && Character.isLetter(c)) {
				return false;
			}
		}
		String[] words = body.toLowerCase(Locale.ROOT).split("[^a-z']+");
		int total = 0;
		int known = 0;
		for (String word : words) {
			if (word.isEmpty()) {
				continue;
			}
			total++;
			if (COMMON.contains(word)) {
				known++;
			}
		}
		return total == 0 || known * 2 >= total;
	}

	private static boolean mentionsSelf(Split split) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return false;
		}
		StringBuilder prefix = new StringBuilder();
		for (Segment segment : split.prefix()) {
			prefix.append(segment.text());
		}
		return prefix.indexOf(mc.player.getGameProfile().name()) >= 0;
	}

	private static Split split(Component message, String bodyHint) {
		List<Segment> segments = new ArrayList<>();
		message.visit((style, text) -> {
			if (!text.isEmpty()) {
				segments.add(new Segment(style, text));
			}
			return Optional.empty();
		}, Style.EMPTY);
		StringBuilder builder = new StringBuilder();
		for (Segment segment : segments) {
			builder.append(segment.text());
		}
		String plain = builder.toString();
		int start = -1;
		if (bodyHint != null && !bodyHint.isBlank()) {
			start = plain.lastIndexOf(bodyHint);
		}
		if (start < 0) {
			Matcher matcher = PREFIX.matcher(plain);
			start = matcher.find() ? matcher.end() : 0;
		}
		String body = plain.substring(start);
		if (body.isBlank()) {
			return null;
		}
		List<Segment> prefix = new ArrayList<>();
		Style bodyStyle = Style.EMPTY;
		int position = 0;
		for (Segment segment : segments) {
			int end = position + segment.text().length();
			if (end <= start) {
				prefix.add(segment);
			} else {
				if (position < start) {
					prefix.add(new Segment(segment.style(), segment.text().substring(0, start - position)));
				}
				bodyStyle = segment.style();
				break;
			}
			position = end;
		}
		return new Split(prefix, bodyStyle, body, plain);
	}
}
