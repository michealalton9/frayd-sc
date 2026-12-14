package com.dev.client.module.render;

import com.dev.client.config.FraydConfig;
import com.dev.client.module.ModuleManager;
import com.dev.client.setting.BooleanSetting;
import com.dev.client.setting.ButtonSetting;
import com.dev.client.setting.EnumSetting;
import com.dev.client.setting.HeaderSetting;
import com.dev.client.setting.KeybindSetting;
import com.dev.client.setting.NumberSetting;
import com.dev.client.setting.TextSetting;
import com.dev.client.text.TextRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public class DonutFinder extends BaseFinder {
	private final HeaderSetting huntHeader = register(new HeaderSetting("Hunt"));
	private final EnumSetting<DonutHunt.Mode> huntMode = register(new EnumSetting<>("Hunt Mode", DonutHunt.Mode.TUNNEL));
	private final NumberSetting digDepth = register(new NumberSetting("Dig Depth", -58, -62, 0, 1, ""));
	private final EnumSetting<DonutHunt.Heading> tunnelDirection = register(new EnumSetting<>("Hunt Direction", DonutHunt.Heading.FACING));
	private final NumberSetting flyDistance = register(new NumberSetting("Fly Distance", 600, 100, 5000, 50, " blocks"));
	private final TextSetting rtpCommand = register(new TextSetting("RTP Command", "rtp east", 64));
	private final BooleanSetting freecam = register(new BooleanSetting("Freecam", false));
	private final BooleanSetting moveCam = register(new BooleanSetting("MoveCam 2 Highest", false));
	private final NumberSetting orbitRadius = register(new NumberSetting("Orbit Radius", 16, 0, 128, 0.5, " blocks"));
	private final NumberSetting orbitHeight = register(new NumberSetting("Orbit Height", 25, 2, 200, 0.5, " blocks"));
	private final KeybindSetting skipKey = register(new KeybindSetting("Skip"));
	private final NumberSetting rtpCooldown = register(new NumberSetting("RTP Cooldown", 15, 0, 120, 1, " s"));
	private final NumberSetting scanTime = register(new NumberSetting("Scan Time", 10, 3, 60, 1, " s"));
	private final BooleanSetting stopOnBase = register(new BooleanSetting("Stop On Base", true));
	private final NumberSetting stopHealth = register(new NumberSetting("Stop Below Health", 10, 0, 19, 1, " HP"));
	private final ButtonSetting startHunt = register(new ButtonSetting("Start Hunt", this::startHunt));
	private final ButtonSetting stopHunt = register(new ButtonSetting("Stop Hunt", this::stopHunt));

	private final DonutHunt hunt = new DonutHunt();
	private boolean skipHeld;
	private boolean wasSpectating;

	public DonutFinder() {
		super("DonutFinder", "BaseFinder for DonutSMP-style servers that hide the underground behind fake deepslate: reads what still leaks "
				+ "through (block entities, light, entities, players, sounds, sideways deepslate) and scans the real underground once it loads "
				+ "around you. Hunt digs down to Y -58 and tunnels, uses /rtp or flies with an elytra to load new underground.", true);
		this.tunnelDirection.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.TUNNEL || this.huntMode.get() == DonutHunt.Mode.FLY);
		this.flyDistance.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.FLY);
		this.rtpCommand.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.RTP);
		this.rtpCooldown.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.RTP);
		this.freecam.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.RTP);
		this.stopOnBase.visibleWhen(() -> !(this.huntMode.get() == DonutHunt.Mode.RTP && this.freecam.get()));
		this.moveCam.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.RTP && this.freecam.get());
		this.orbitRadius.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.RTP && this.freecam.get() && this.moveCam.get());
		this.orbitHeight.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.RTP && this.freecam.get() && this.moveCam.get());
		this.skipKey.visibleWhen(() -> this.huntMode.get() == DonutHunt.Mode.RTP && this.freecam.get() && this.moveCam.get());
	}

	private DonutHunt.Settings huntSettings() {
		return new DonutHunt.Settings(this.huntMode.get(), (int) Math.round(this.digDepth.get()), this.tunnelDirection.get(), this.rtpCommand.get(),
				this.scanTime.get(), this.rtpCooldown.get(), this.stopOnBase.get(), this.stopHealth.get(),
				this.flyDistance.get(), this.freecam.get(), this.moveCam.get(), this.orbitRadius.get(),
				this.orbitHeight.get());
	}

	private void startHunt() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		if (!isEnabled()) {
			setEnabled(true);
		}
		this.hunt.stop(mc, null);
		this.hunt.start(mc, huntSettings(), newBases());
	}

	private void stopHunt() {
		this.hunt.stop(Minecraft.getInstance(), "you pressed Stop Hunt");
	}

	public void applyAim() {
		if (isEnabled()) {
			this.hunt.lookDown(Minecraft.getInstance());
		}
	}

	public void onGameMessage(Component message) {
		if (isEnabled()) {
			this.hunt.onMessage(message.getString());
		}
	}

	@Override
	protected void onDisable() {
		this.hunt.stop(Minecraft.getInstance(), "DonutFinder was turned off");
		super.onDisable();
	}

	@Override
	public void tick(Minecraft mc) {
		super.tick(mc);
		if (isEnabled()) {
			boolean held = this.skipKey.isBound() && mc.screen == null
					&& InputConstants.isKeyDown(mc.getWindow(), this.skipKey.get());
			if (held && !this.skipHeld) {
				this.hunt.skip();
			}
			this.skipHeld = held;
			this.hunt.tick(mc, huntSettings(), this, scanner().pendingEmpty());
			Freecam freecam = ModuleManager.get(Freecam.class);
			boolean spectating = this.hunt.spectating() && freecam.orbitRadius() >= 0.0;
			if (spectating) {
				this.orbitRadius.set(freecam.orbitRadius());
				this.orbitHeight.set(freecam.orbitHeight());
			} else if (this.wasSpectating) {
				FraydConfig.save();
			}
			this.wasSpectating = spectating;
		}
	}

	@Override
	public void renderHud(GuiGraphics graphics, Minecraft mc) {
		super.renderHud(graphics, mc);
		String status = isEnabled() ? this.hunt.status() : null;
		if (status != null) {
			TextRenderer text = TextRenderer.hud().scaled(0.7F);
			text.draw(graphics, prefix() + status, 4, graphics.guiHeight() - 4 - text.lineHeight() * 2, 0xFFAAAAAA, true);
		}
	}
}
