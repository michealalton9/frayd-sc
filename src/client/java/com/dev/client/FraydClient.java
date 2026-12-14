package com.dev.client;

import com.dev.client.module.render.HandOutline;
import com.dev.Frayd;
import com.dev.client.command.FraydCommands;
import com.dev.client.command.VClip;
import com.dev.client.config.FraydConfig;
import com.dev.client.config.Presets;
import com.dev.client.gui.ClickGuiScreen;
import com.dev.client.gui.WorldUi;
import com.dev.client.gui.component.ExordiumNotice;
import com.dev.client.hook.InputHooks;
import com.dev.client.hud.HudManager;
import com.dev.client.hud.PingTracker;
import com.dev.client.hud.TpsTracker;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.combat.Velocity;
import com.dev.client.module.movement.AirJump;
import com.dev.client.module.movement.AirPlace;
import com.dev.client.module.movement.Excavator;
import com.dev.client.module.movement.AntiAfk;
import com.dev.client.module.movement.AutoMove;
import com.dev.client.module.movement.AutoBridger;
import com.dev.client.module.movement.AutoJump;
import com.dev.client.module.movement.ElytraFly;
import com.dev.client.module.movement.Flight;
import com.dev.client.module.movement.Jesus;
import com.dev.client.module.movement.Parkour;
import com.dev.client.module.movement.ScreenMovement;
import com.dev.client.module.movement.Step;
import com.dev.client.module.other.GoogleTranslate;
import com.dev.client.module.other.NoFall;
import com.dev.client.module.other.RubberNotif;
import com.dev.client.module.overheat.Overheat;
import com.dev.client.module.render.BaseFinder;
import com.dev.client.module.render.DonutFinder;
import com.dev.client.module.render.AmbientPass;
import com.dev.client.module.render.MotionBlur;
import com.dev.client.module.render.Fog;
import com.dev.client.module.render.PlayerDiEsti;
import com.dev.client.module.render.Trails;
import com.dev.client.module.combat.Confuse;
import com.dev.client.module.render.SusChunks;
import com.dev.client.module.render.CosmeticLayer;
import com.dev.client.module.render.Cosmetics;
import com.dev.client.module.render.BlockEsp;
import com.dev.client.module.render.BlockSelection;
import com.dev.client.module.render.EntityEsp;
import com.dev.client.module.render.EyeFinder;
import com.dev.client.module.render.Freecam;
import com.dev.client.module.render.HitChams;
import com.dev.client.module.render.HitRange;
import com.dev.client.module.render.ItemHighlight;
import com.dev.client.module.render.ItemLocator;
import com.dev.client.module.render.LightOverlay;
import com.dev.client.module.render.KillEffects;
import com.dev.client.module.render.LogOutEsp;
import com.dev.client.module.render.NoRender;
import com.dev.client.module.render.PlayerEsp;
import com.dev.client.module.render.PlayerTracer;
import com.dev.client.module.render.Trajectories;
import com.dev.client.module.render.WorldBuffers;
import com.dev.client.module.render.WorldRenderTypes;
import com.dev.client.module.render.StructureEsp;
import com.dev.client.module.render.ToolTips;
import com.dev.client.module.render.GamemodeAlert;
import com.dev.client.module.render.XrayBrute;
import com.dev.client.module.render.XrayFilter;
import com.dev.client.overlay.OverlayRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

public class FraydClient implements ClientModInitializer {
	public static KeyMapping openMenu;
	private static volatile boolean running;
	private static boolean registered;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Frayd.id("main"));
		openMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.frayd.open_menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, category));
		start();
	}

	public static boolean isMenuKey(KeyEvent event) {
		return openMenu != null ? openMenu.matches(event) : event.key() == GLFW.GLFW_KEY_PERIOD;
	}

	public static boolean isRunning() {
		return running;
	}

	public static void start() {
		FraydConfig.load();
		Presets.load();
		register();
		running = true;
		FraydCommands.registerNow();
	}

	public static void stop() {
		running = false;
	}

	private static void register() {
		WorldRenderTypes.register();
		ItemHighlight.register();
		HandOutline.register();
		AmbientPass.register();
		MotionBlur.register();
		Fog.register();
		OverlayRenderer.register();
		if (registered) {
			return;
		}
		registered = true;
		HudManager.register();
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (running) {
				ModuleManager.get(ToolTips.class).addLines(stack, flag, lines);
			}
		});
		TooltipComponentCallback.EVENT.register(data -> running ? ToolTips.client(data) : null);
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new CosmeticLayer(avatar));
			}
		});
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!running) {
				return true;
			}
			ModuleManager.get(KillEffects.class).onGameMessage(message);
			ModuleManager.get(DonutFinder.class).onGameMessage(message);
			return ModuleManager.get(GoogleTranslate.class).allowGame(message, overlay);
		});
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> !running || ModuleManager.get(GoogleTranslate.class).allowChat(message, signed, sender));
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> !running || !VClip.handleChat(message));
		NoRender.registerHudHooks();
		WorldRenderEvents.BEFORE_DEBUG_RENDER.register(context -> {
			if (!running) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			ModuleManager.get(LightOverlay.class).render(mc);
			ModuleManager.get(BlockEsp.class).render(mc);
			ModuleManager.get(StructureEsp.class).render(mc);
			ModuleManager.get(BaseFinder.class).render(mc);
			ModuleManager.get(DonutFinder.class).render(mc);
			ModuleManager.get(SusChunks.class).render(mc);
			ModuleManager.get(PlayerDiEsti.class).render(mc);
			ModuleManager.get(GamemodeAlert.class).render(mc);
			ModuleManager.get(XrayBrute.class).render(mc);
			ModuleManager.get(EntityEsp.class).render(mc);
			ModuleManager.get(PlayerEsp.class).render(mc);
			ModuleManager.get(PlayerTracer.class).render(mc);
			ModuleManager.get(Trajectories.class).render(mc);
			ModuleManager.get(EyeFinder.class).render(mc);
			ModuleManager.get(ItemLocator.class).render(mc);
			ModuleManager.get(HitRange.class).render(mc);
			ModuleManager.get(LogOutEsp.class).render(mc);
			ModuleManager.get(BlockSelection.class).render(mc);
			ModuleManager.get(AirPlace.class).render(mc);
			ModuleManager.get(Excavator.class).render(mc);
			ModuleManager.get(AutoMove.class).render(mc);
			ModuleManager.get(KillEffects.class).render(mc);
			ModuleManager.get(HitChams.class).render(mc);
			ModuleManager.get(Trails.class).render(mc);
			ModuleManager.get(Confuse.class).render(mc);
			WorldUi.renderWorld(mc);
		});
		WorldRenderEvents.END_MAIN.register(context -> {
			if (!running) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			AmbientPass.endMain(mc);
			Fog.endMain(mc);
			MotionBlur.endMain(mc);
			WorldBuffers.flush(mc);
			ModuleManager.get(ItemLocator.class).flushHighlight(mc);
		});
		WorldRenderEvents.START_MAIN.register(context -> {
			if (running) {
				AmbientPass.startMain(Minecraft.getInstance());
			}
		});
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			if (running) {
				ModuleManager.get(BlockEsp.class).onChunkLoad(level, chunk);
				ModuleManager.get(BaseFinder.class).onChunkLoad(level, chunk);
				ModuleManager.get(DonutFinder.class).onChunkLoad(level, chunk);
				ModuleManager.get(SusChunks.class).onChunkLoad(level, chunk);
				ModuleManager.get(PlayerDiEsti.class).onChunkLoad(level, chunk);
			}
		});
		ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			if (running) {
				ModuleManager.get(BlockEsp.class).onChunkUnload(level, chunk);
				ModuleManager.get(BaseFinder.class).onChunkUnload(level, chunk);
				ModuleManager.get(DonutFinder.class).onChunkUnload(level, chunk);
				ModuleManager.get(SusChunks.class).onChunkUnload(level, chunk);
				ModuleManager.get(PlayerDiEsti.class).onChunkUnload(level, chunk);
			}
		});
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> {
			if (running) {
				FraydCommands.register(dispatcher);
			}
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			if (!running) {
				return;
			}
			TpsTracker.reset();
			PingTracker.reset();
			ModuleManager.get(Freecam.class).setEnabled(false);
			ModuleManager.get(AutoBridger.class).setEnabled(false);
			ModuleManager.get(XrayBrute.class).onJoin(client);
			ModuleManager.get(StructureEsp.class).onJoin(client);
			ModuleManager.get(BaseFinder.class).onJoin(client);
			ModuleManager.get(DonutFinder.class).onJoin(client);
			ModuleManager.get(PlayerDiEsti.class).onJoin(client);
			ModuleManager.get(LogOutEsp.class).reset();
			ModuleManager.get(KillEffects.class).reset();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			PingTracker.reset();
			ModuleManager.get(GoogleTranslate.class).reset();
			ModuleManager.get(Excavator.class).reset();
			ModuleManager.get(LogOutEsp.class).reset();
			ModuleManager.get(KillEffects.class).reset();
		});
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (running) {
				ModuleManager.get(LogOutEsp.class).onLoad(entity);
				ModuleManager.get(BaseFinder.class).onEntityLoad(entity);
				ModuleManager.get(DonutFinder.class).onEntityLoad(entity);
			}
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (running) {
				ModuleManager.get(LogOutEsp.class).onUnload(entity, level);
			}
		});
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			if (!running) {
				return;
			}
			ModuleManager.get(NoFall.class).tick(client);
			ModuleManager.get(Confuse.class).tick(client);
			ModuleManager.get(AutoBridger.class).startTick(client);
			ModuleManager.get(AirJump.class).tick(client);
			ModuleManager.get(Step.class).tick(client);
			ModuleManager.get(AutoJump.class).tick(client);
			ModuleManager.get(Flight.class).tick(client);
			ModuleManager.get(ElytraFly.class).tick(client);
			ModuleManager.get(Velocity.class).tick(client);
			ModuleManager.get(Jesus.class).tick(client);
			ScreenMovement.tick(client);
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (!running) {
				return;
			}
			PingTracker.tick(client);
			ModuleManager.get(RubberNotif.class).tick(client);
			ModuleManager.get(Trails.class).tick(client);
			ModuleManager.get(GoogleTranslate.class).tick();
			boolean menu = InputHooks.takeMenuRequest();
			while (openMenu != null && openMenu.consumeClick()) {
				menu = true;
			}
			if (menu && client.screen == null) {
				if (WorldUi.enabled()) {
					WorldUi.toggle(client);
				} else {
					ExordiumNotice.menuOpened();
					client.setScreen(new ClickGuiScreen());
				}
			}
			WorldUi.tick(client);
			ModuleManager.get(Parkour.class).tick(client);
			ModuleManager.get(BlockEsp.class).tick(client);
			XrayFilter.sync(client);
			ModuleManager.get(XrayBrute.class).tick(client);
			ModuleManager.get(StructureEsp.class).tick(client);
			BaseFinder.newScanTick();
			ModuleManager.get(BaseFinder.class).tick(client);
			ModuleManager.get(DonutFinder.class).tick(client);
			ModuleManager.get(SusChunks.class).tick(client);
			ModuleManager.get(PlayerDiEsti.class).tick(client);
			ModuleManager.get(GamemodeAlert.class).tick(client);
			ModuleManager.get(AntiAfk.class).tick(client);
			ModuleManager.get(LightOverlay.class).tick(client);
			ModuleManager.get(Freecam.class).tick(client);
			ModuleManager.get(Overheat.class).tick(client);
			ModuleManager.get(KillEffects.class).tick(client);
			ModuleManager.get(Cosmetics.class).tick(client);
			ModuleManager.get(ElytraFly.class).endTick();
		});
	}
}
