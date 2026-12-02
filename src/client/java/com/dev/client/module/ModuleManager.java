package com.dev.client.module;

import com.dev.client.config.FraydConfig;
import com.dev.client.module.combat.AimAssist;
import com.dev.client.module.combat.AutoArmor;
import com.dev.client.module.combat.Hitboxes;
import com.dev.client.module.combat.Criticals;
import com.dev.client.module.combat.Velocity;
import com.dev.client.module.movement.Flight;
import com.dev.client.module.movement.Speed;
import com.dev.client.module.movement.AirJump;
import com.dev.client.module.movement.AutoJump;
import com.dev.client.module.movement.AirPlace;
import com.dev.client.module.movement.Jesus;
import com.dev.client.module.movement.TridentBoost;
import com.dev.client.module.movement.Timer;
import com.dev.client.module.render.LogOutEsp;
import com.dev.client.module.render.FreeLook;
import com.dev.client.module.render.LightOverlay;
import com.dev.client.module.render.BaseFinder;
import com.dev.client.module.render.Cosmetics;
import com.dev.client.module.render.HitChams;
import com.dev.client.module.render.KillEffects;
import com.dev.client.module.render.WorldClientUi;
import com.dev.client.module.combat.AttributeSwap;
import com.dev.client.module.combat.AutoAttack;
import com.dev.client.module.combat.AutoTotem;
import com.dev.client.module.combat.BowAimAssist;
import com.dev.client.module.combat.CrystalAssist;
import com.dev.client.module.movement.AutoBridger;
import com.dev.client.module.movement.GuiMove;
import com.dev.client.module.movement.Parkour;
import com.dev.client.module.movement.SafeWalk;
import com.dev.client.module.movement.Sprint;
import com.dev.client.module.movement.WTap;
import com.dev.client.module.other.AntiHunger;
import com.dev.client.module.other.NoFall;
import com.dev.client.module.other.NoHack;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.other.Reach;
import com.dev.client.module.movement.Step;
import com.dev.client.module.render.BlockEsp;
import com.dev.client.module.render.BlockSelection;
import com.dev.client.module.render.EntityEsp;
import com.dev.client.module.render.EyeFinder;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.Fullbright;
import com.dev.client.module.render.HitRange;
import com.dev.client.module.render.ItemLocator;
import com.dev.client.module.render.Nametags;
import com.dev.client.module.render.NoRender;
import com.dev.client.module.render.PlayerEsp;
import com.dev.client.module.render.PlayerTracer;
import com.dev.client.module.render.StreamBypass;
import com.dev.client.module.render.TimeChanger;
import com.dev.client.module.render.UiMove;
import com.dev.client.module.render.Trajectories;
import com.dev.client.module.render.ViewClip;
import com.dev.client.module.render.Xray;
import com.dev.client.module.render.XrayBrute;
import com.dev.client.module.render.Zoom;
import com.dev.client.hud.HudSettings;
import com.dev.client.setting.KeybindSetting;
import net.minecraft.client.Minecraft;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ModuleManager {
	private static final List<Module> MODULES = List.of(
			new NoHack(),
			new AimAssist(),
			new AttributeSwap(),
			new AutoAttack(),
			new AutoTotem(),
			new BowAimAssist(),
			new CrystalAssist(),
			new Reach(),
			new AutoArmor(),
			new Hitboxes(),
			new Criticals(),
			new Velocity(),

			new Sprint(),
			new WTap(),
			new Step(),
			new AutoBridger(),
			new SafeWalk(),
			new Parkour(),
			new GuiMove(),
			new NoFall(),
			new AntiHunger(),
			new Flight(),
			new Speed(),
			new AirJump(),
			new AutoJump(),
			new AirPlace(),
			new Jesus(),
			new TridentBoost(),
			new Timer(),

			new BlockSelection(),
			new BlockEsp(),
			new Xray(),
			new XrayBrute(),
			new PlayerEsp(),
			new EntityEsp(),
			new EyeFinder(),
			new Fullbright(),
			new ItemLocator(),
			new HitRange(),
			new Nametags(),
			new NoRender(),
			new TimeChanger(),
			new PlayerTracer(),
			new Trajectories(),
			new Freecam(),
			new ViewClip(),
			new Zoom(),
			new StreamBypass(),
			new UiMove(),
			new Overheat(),
			new LogOutEsp(),
			new FreeLook(),
			new LightOverlay(),
			new BaseFinder(),
			new Cosmetics(),
			new HitChams(),
			new WorldClientUi(),
			new KillEffects()
	);

	private static final Set<Class<? extends Module>> UNSAFE = Set.of(NoFall.class, Reach.class, AntiHunger.class, Hitboxes.class,
			Criticals.class, Velocity.class, Flight.class, Speed.class, AirJump.class, AirPlace.class, Jesus.class, TridentBoost.class,
			Timer.class, Step.class, Overheat.class);
	private static final Map<Class<? extends Module>, Module> BY_CLASS = new HashMap<>();

	static {
		for (Module module : MODULES) {
			BY_CLASS.put(module.getClass(), module);
		}
	}

	private ModuleManager() {
	}

	private static final Comparator<Module> MENU_ORDER = Comparator
			.comparing((Module module) -> Character.toLowerCase(module.getName().charAt(0)))
			.thenComparingInt(module -> module.getName().length())
			.thenComparing(Module::getName, String.CASE_INSENSITIVE_ORDER);

	public static List<Module> all() {
		return MODULES;
	}

	public static List<Module> byCategory(Category category) {
		return MODULES.stream()
				.filter(m -> m.getCategory() == category)
				.sorted(MENU_ORDER)
				.toList();
	}

	public static void onKeyPressed(int key) {
		Minecraft mc = Minecraft.getInstance();
		if (key == KeybindSetting.NONE || mc.screen != null || mc.player == null) {
			return;
		}
		boolean toggled = false;
		for (Module module : MODULES) {
			if (module.getKeybind().get() == key && !module.isStub() && !module.holdsKey()) {
				module.toggle();
				toggled = true;
			}
		}
		if (toggled) {
			FraydConfig.save();
		}
	}

	public static boolean isHidden(Module module) {
		return HudSettings.BYPASS.get() && UNSAFE.contains(module.getClass()) || !HudSettings.SHOW_STUB.get() && module.isStub();
	}

	public static <T extends Module> T get(Class<T> type) {
		return type.cast(BY_CLASS.get(type));
	}
}
