package com.dev.client.inject;

import net.minecraft.world.InteractionHand;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import com.dev.client.hook.HandHooks;
import com.dev.client.hook.CameraHooks;
import com.dev.client.hook.EntityHooks;
import com.dev.client.hook.FluidHooks;
import com.dev.client.hook.FogHooks;
import com.dev.client.hook.GameRendererHooks;
import com.dev.client.hook.GuiHooks;
import com.dev.client.hook.InputHooks;
import com.dev.client.hook.ItemHooks;
import com.dev.client.hook.LevelHooks;
import com.dev.client.hook.LightHooks;
import com.dev.client.hook.ModelHooks;
import com.dev.client.hook.OverlayHooks;
import com.dev.client.hook.PacketHooks;
import com.dev.client.hook.PlayerHooks;
import com.dev.client.hook.SkyHooks;
import com.dev.client.hook.SodiumSupport;
import com.dev.client.hook.XrayHooks;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.renderer.EndFlashState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import net.minecraft.client.renderer.fog.environment.WaterFogEnvironment;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

final class Patches {
	private Patches() {
	}

	static List<Patch> all() {
		List<Patch> patches = new ArrayList<>(vanilla());
		if (SodiumSupport.isSupported()) {
			patches.addAll(SodiumPatches.all());
		}
		return patches;
	}

	private static List<Patch> vanilla() {
		return List.of(
				Patch.method(Camera.class, "setup", void.class, Level.class, Entity.class, boolean.class, boolean.class, float.class)
						.returns().self().run(CameraHooks.class, "afterSetup"),
				Patch.method(Camera.class, "setup", void.class, Level.class, Entity.class, boolean.class, boolean.class, float.class)
						.wrap(Entity.class, "getViewYRot", float.class, float.class).with(CameraHooks.class, "viewYRot"),
				Patch.method(Camera.class, "setup", void.class, Level.class, Entity.class, boolean.class, boolean.class, float.class)
						.wrap(Entity.class, "getViewXRot", float.class, float.class).with(CameraHooks.class, "viewXRot"),
				Patch.method(Camera.class, "tick", void.class)
						.wrap(Entity.class, "getEyeHeight", float.class).with(CameraHooks.class, "eyeHeight"),
				Patch.method(Camera.class, "getMaxZoom", float.class, float.class)
						.head().self().replace(CameraHooks.class, "maxZoom"),

				Patch.method(ClientCommonPacketListenerImpl.class, "send", void.class, Packet.class)
						.head().run(PacketHooks.class, "beforeSend"),
				Patch.method(ClientPacketListener.class, "handleSetTime", void.class, ClientboundSetTimePacket.class)
						.tail().run(PacketHooks.class, "afterSetTime"),
				Patch.method(ClientPacketListener.class, "handlePongResponse", void.class, ClientboundPongResponsePacket.class)
						.head().run(PacketHooks.class, "pongResponse"),
				Patch.method(ClientPacketListener.class, "handleDamageEvent", void.class, ClientboundDamageEventPacket.class)
						.tail().run(PacketHooks.class, "afterDamageEvent"),
				Patch.method(ClientPacketListener.class, "handleSetEntityMotion", void.class, ClientboundSetEntityMotionPacket.class)
						.wrap(Entity.class, "lerpMotion", void.class, Vec3.class).with(PacketHooks.class, "entityMotion"),
				Patch.method(ClientPacketListener.class, "handleMovePlayer", void.class, ClientboundPlayerPositionPacket.class)
						.head().run(PacketHooks.class, "playerPosition"),
				Patch.method(ClientPacketListener.class, "handleMoveVehicle", void.class, ClientboundMoveVehiclePacket.class)
						.head().cancel(PacketHooks.class, "moveVehicle"),
				Patch.method(AbstractBoat.class, "tick", void.class)
						.wrap(AbstractBoat.class, "move", void.class, MoverType.class, Vec3.class).with(EntityHooks.class, "boatMove"),
				Patch.method(LocalPlayer.class, "rideTick", void.class)
						.wrap(AbstractBoat.class, "setInput", void.class, boolean.class, boolean.class, boolean.class, boolean.class).with(PlayerHooks.class, "boatInput"),
				Patch.method(ClientPacketListener.class, "handleExplosion", void.class, ClientboundExplodePacket.class)
						.tail().run(PacketHooks.class, "afterExplosion"),
				Patch.method(Entity.class, "updateFluidHeightAndDoFluidPushing", boolean.class, TagKey.class, double.class)
						.wrap(Entity.class, "setDeltaMovement", void.class, Vec3.class).with(EntityHooks.class, "fluidPush"),
				Patch.method(Entity.class, "move", void.class, MoverType.class, Vec3.class)
						.wrap(Entity.class, "maybeBackOffFromEdge", Vec3.class, Vec3.class, MoverType.class).with(EntityHooks.class, "backOffFromEdge"),
				Patch.method(Entity.class, "push", void.class, double.class, double.class, double.class)
						.head().self().cancel(EntityHooks.class, "push"),
				Patch.method(LocalPlayer.class, "moveTowardsClosestSpace", void.class, double.class, double.class)
						.head().self().cancel(PlayerHooks.class, "pushOutOfBlocks"),
				Patch.method(FishingHook.class, "pullEntity", void.class, Entity.class)
						.head().self().cancel(EntityHooks.class, "fishingPull"),

				Patch.method(Entity.class, "moveRelative", void.class, float.class, Vec3.class)
						.head().self().cancel(PlayerHooks.class, "moveRelative"),
				Patch.method(Entity.class, "isSuppressingBounce", boolean.class)
						.returns().self().modify(EntityHooks.class, "suppressBounce"),
				Patch.method(EntityRenderer.class, "extractRenderState", void.class, Entity.class, EntityRenderState.class, float.class)
						.wrap(Minecraft.class, "shouldEntityAppearGlowing", boolean.class, Entity.class).with(EntityHooks.class, "appearGlowing"),
				Patch.method(EntityRenderer.class, "extractRenderState", void.class, Entity.class, EntityRenderState.class, float.class)
						.wrap(Entity.class, "getTeamColor", int.class).with(EntityHooks.class, "teamColor"),
				Patch.method(EntityRenderer.class, "getNameTag", Component.class, Entity.class)
						.head().cancel(EntityHooks.class, "hideNameTag"),

				Patch.method(FogRenderer.class, "setupFog", Vector4f.class, Camera.class, int.class, DeltaTracker.class, float.class, ClientLevel.class)
						.wrap(FogRenderer.class, "updateBuffer", void.class, ByteBuffer.class, int.class, Vector4f.class,
								float.class, float.class, float.class, float.class, float.class, float.class)
						.with(FogHooks.class, "updateBuffer"),

				Patch.method(GameRenderer.class, "renderLevel", void.class, DeltaTracker.class)
						.wrap(Math.class, "max", float.class, float.class, float.class).with(GameRendererHooks.class, "screenWarp"),
				Patch.method(GameRenderer.class, "renderLevel", void.class, DeltaTracker.class)
						.wrap(Camera.class, "rotation", Quaternionf.class).with(GameRendererHooks.class, "viewRotation"),
				Patch.method(GameRenderer.class, "getFov", float.class, Camera.class, float.class, boolean.class)
						.returns().self().modify(GameRendererHooks.class, "fov"),
				Patch.method(GameRenderer.class, "pick", void.class, float.class)
						.returns().run(GameRendererHooks.class, "afterPick"),
				Patch.method(GameRenderer.class, "renderItemInHand", void.class, float.class, boolean.class, Matrix4f.class)
						.head().run(GameRendererHooks.class, "beforeItemInHand"),
				Patch.method(GameRenderer.class, "renderItemInHand", void.class, float.class, boolean.class, Matrix4f.class)
						.head().cancel(GameRendererHooks.class, "hideHand"),
				Patch.method(LevelRenderer.class, "submitEntities", void.class, PoseStack.class, LevelRenderState.class, SubmitNodeCollector.class)
						.head().run(LevelHooks.class, "beforeSubmitEntities"),
				Patch.method(ItemInHandRenderer.class, "renderHandsWithItems", void.class, float.class, PoseStack.class, SubmitNodeCollector.class,
								LocalPlayer.class, int.class)
						.wrap(ItemInHandRenderer.class, "renderArmWithItem", void.class, AbstractClientPlayer.class, float.class, float.class,
								InteractionHand.class, float.class, ItemStack.class, float.class, PoseStack.class, SubmitNodeCollector.class, int.class)
						.with(HandHooks.class, "armWithItem"),
				Patch.method(ItemInHandRenderer.class, "renderHandsWithItems", void.class, float.class, PoseStack.class, SubmitNodeCollector.class,
								LocalPlayer.class, int.class)
						.returns().run(HandHooks.class, "afterHands"),
				Patch.method(GameRenderer.class, "renderItemInHand", void.class, float.class, boolean.class, Matrix4f.class)
						.wrap(GameRenderer.class, "bobView", void.class, PoseStack.class, float.class).with(HandHooks.class, "bobView"),
				Patch.method(ScreenEffectRenderer.class, "renderFire", void.class, PoseStack.class, MultiBufferSource.class, TextureAtlasSprite.class)
						.head().run(HandHooks.class, "beforeFire"),
				Patch.method(ScreenEffectRenderer.class, "renderFire", void.class, PoseStack.class, MultiBufferSource.class, TextureAtlasSprite.class)
						.returns().run(HandHooks.class, "afterFire"),
				Patch.method(LivingEntity.class, "getCurrentSwingDuration", int.class)
						.returns().self().modify(HandHooks.class, "swingDuration"),
				Patch.method(AvatarRenderer.class, "renderHand", void.class, PoseStack.class, SubmitNodeCollector.class, int.class, Identifier.class,
								ModelPart.class, boolean.class)
						.head().self().cancel(ModelHooks.class, "renderHand"),
				Patch.method(ModelFeatureRenderer.class, "renderModel", void.class, SubmitNodeStorage.ModelSubmit.class, RenderType.class,
								VertexConsumer.class, OutlineBufferSource.class, MultiBufferSource.BufferSource.class)
						.afterCall(Model.class, "setupAnim", void.class, Object.class).run(ModelHooks.class, "afterModelSetup"),
				Patch.method(LivingEntityRenderer.class, "submit", void.class, LivingEntityRenderState.class, PoseStack.class,
								SubmitNodeCollector.class, CameraRenderState.class)
						.afterCall(EntityModel.class, "setupAnim", void.class, Object.class).self().run(ModelHooks.class, "afterLayerSetup"),
				Patch.method(GameRenderer.class, "render", void.class, DeltaTracker.class, boolean.class)
						.head().run(GameRendererHooks.class, "startFrame"),
				Patch.method(GameRenderer.class, "render", void.class, DeltaTracker.class, boolean.class)
						.afterCall(GuiRenderState.class, "reset", void.class).run(GameRendererHooks.class, "beginGui"),
				Patch.method(GameRenderer.class, "render", void.class, DeltaTracker.class, boolean.class)
						.wrap(GuiRenderer.class, "render", void.class, GpuBufferSlice.class).with(GameRendererHooks.class, "renderGui"),

				Patch.method(Gui.class, "renderVignette", void.class, GuiGraphics.class, Entity.class)
						.head().cancel(GuiHooks.class, "hideVignette"),
				Patch.method(Gui.class, "renderSpyglassOverlay", void.class, GuiGraphics.class, float.class)
						.head().cancel(GuiHooks.class, "hideSpyglass"),
				Patch.method(Gui.class, "renderPortalOverlay", void.class, GuiGraphics.class, float.class)
						.head().cancel(GuiHooks.class, "hidePortal"),
				Patch.method(Gui.class, "renderConfusionOverlay", void.class, GuiGraphics.class, float.class)
						.head().cancel(GuiHooks.class, "hideNausea"),
				Patch.method(Gui.class, "renderTextureOverlay", void.class, GuiGraphics.class, Identifier.class, float.class)
						.head().cancel(GuiHooks.class, "hideTextureOverlay"),
				Patch.method(Gui.class, "nextContextualInfoState")
						.returns().modify(GuiHooks.class, "contextualInfo"),
				Patch.method(PlayerTabOverlay.class, "getPlayerInfos", List.class)
						.constant(80L).modify(GuiHooks.class, "tabSize"),
				Patch.method(PlayerTabOverlay.class, "render", void.class, GuiGraphics.class, int.class, Scoreboard.class, Objective.class)
						.constant(20).modify(GuiHooks.class, "tabColumnHeight"),
				Patch.method(PlayerTabOverlay.class, "render", void.class, GuiGraphics.class, int.class, Scoreboard.class, Objective.class)
						.wrap(Math.class, "min", int.class, int.class, int.class).with(GuiHooks.class, "tabWidth"),
				Patch.method(PlayerTabOverlay.class, "getNameForDisplay", Component.class, PlayerInfo.class)
						.head().replace(GuiHooks.class, "tabName"),
				Patch.method(PlayerTabOverlay.class, "renderPingIcon", void.class, GuiGraphics.class, int.class, int.class, int.class, PlayerInfo.class)
						.head().cancel(GuiHooks.class, "tabPing"),
				Patch.method(Screen.class, "renderTransparentBackground", void.class, GuiGraphics.class)
						.head().self().cancel(GuiHooks.class, "transparentBackground"),
				Patch.method(Options.class, "getMenuBackgroundBlurriness", int.class)
						.returns().modify(GuiHooks.class, "menuBlurriness"),
				Patch.method(DebugScreenOverlay.class, "render", void.class, GuiGraphics.class)
						.wrap(DebugScreenEntry.class, "display", void.class, DebugScreenDisplayer.class, Level.class, LevelChunk.class, LevelChunk.class)
						.with(GuiHooks.class, "debugEntry"),
				Patch.method(DebugScreenOverlay.class, "renderLines", void.class, GuiGraphics.class, List.class, boolean.class)
						.wrap(GuiGraphics.class, "drawString", void.class, Font.class, String.class, int.class, int.class, int.class, boolean.class)
						.with(GuiHooks.class, "debugLine"),

				Patch.method(ItemStack.class, "getTooltipImage", Optional.class)
						.returns().self().modify(ItemHooks.class, "tooltipImage"),
				Patch.method(ItemEntityRenderer.class, "extractRenderState", void.class, ItemEntity.class, ItemEntityRenderState.class, float.class)
						.tail().run(ItemHooks.class, "afterExtract"),
				Patch.method(ItemEntityRenderer.class, "submit", void.class, ItemEntityRenderState.class, PoseStack.class,
								SubmitNodeCollector.class, CameraRenderState.class)
						.head().run(ItemHooks.class, "beginSubmit"),
				Patch.method(ItemEntityRenderer.class, "submit", void.class, ItemEntityRenderState.class, PoseStack.class,
								SubmitNodeCollector.class, CameraRenderState.class)
						.returns().run(ItemHooks.class, "endSubmit"),
				Patch.method(ItemStackRenderState.LayerRenderState.class, "submit", void.class, PoseStack.class, SubmitNodeCollector.class,
								int.class, int.class, int.class)
						.afterCall(ItemTransform.class, "apply", void.class, boolean.class, PoseStack.Pose.class).self()
						.run(ItemHooks.class, "afterLayerTransform"),

				Patch.method(KeyboardHandler.class, "keyPress", void.class, long.class, int.class, KeyEvent.class)
						.head().cancel(InputHooks.class, "keyPress"),
				Patch.method(KeyboardHandler.class, "charTyped", void.class, long.class, CharacterEvent.class)
						.head().cancel(InputHooks.class, "charTyped"),
				Patch.method(MouseHandler.class, "onButton", void.class, long.class, MouseButtonInfo.class, int.class)
						.head().cancel(InputHooks.class, "mouseButton"),
				Patch.method(KeyboardInput.class, "tick", void.class)
						.tail().self().run(InputHooks.class, "afterInputTick"),

				Patch.method(Level.class, "getDayTime", long.class)
						.head().self().replace(LevelHooks.class, "dayTime"),
				Patch.method(Level.class, "setBlock", boolean.class, BlockPos.class, BlockState.class, int.class, int.class)
						.returns().self().modify(LevelHooks.class, "afterSetBlock"),
				Patch.method(Level.class, "getRainLevel", float.class, float.class)
						.head().self().replace(LevelHooks.class, "weatherLevel"),
				Patch.method(Level.class, "getThunderLevel", float.class, float.class)
						.head().self().replace(LevelHooks.class, "weatherLevel"),
				Patch.method(LevelRenderer.class, "doesMobEffectBlockSky", boolean.class, Camera.class)
						.wrap(LivingEntity.class, "hasEffect", boolean.class, Holder.class).with(LevelHooks.class, "mobEffectBlocksSky"),
				Patch.method(SkyRenderer.class, "renderSkyDisc", void.class, int.class)
						.head().cancel(SkyHooks.class, "skyDisc"),
				Patch.method(SkyRenderer.class, "renderEndSky", void.class)
						.head().cancel(SkyHooks.class, "skyDisc"),
				Patch.method(SkyRenderer.class, "renderDarkDisc", void.class)
						.head().cancel(SkyHooks.class, "hideSkyPart"),
				Patch.method(SkyRenderer.class, "renderSunMoonAndStars", void.class, PoseStack.class, float.class, float.class, float.class,
								MoonPhase.class, float.class, float.class)
						.head().cancel(SkyHooks.class, "hideSkyPart"),
				Patch.method(SkyRenderer.class, "renderSunriseAndSunset", void.class, PoseStack.class, float.class, int.class)
						.head().cancel(SkyHooks.class, "hideSkyPart"),
				Patch.method(SkyRenderer.class, "renderEndFlash", void.class, PoseStack.class, float.class, float.class, float.class)
						.head().cancel(SkyHooks.class, "hideSkyPart"),
				Patch.method(LevelRenderer.class, "renderBlockOutline", void.class, MultiBufferSource.BufferSource.class, PoseStack.class,
								boolean.class, LevelRenderState.class)
						.head().cancel(LevelHooks.class, "hideBlockOutline"),
				Patch.method(LevelRenderer.class, "renderLevel", void.class, GraphicsResourceAllocator.class, DeltaTracker.class, boolean.class,
								Camera.class, Matrix4f.class, Matrix4f.class, Matrix4f.class, GpuBufferSlice.class, Vector4f.class, boolean.class)
						.head().run(LevelHooks.class, "beforeRenderLevel"),

				Patch.method(LightTexture.class, "updateLightTexture", void.class, float.class)
						.wrap(LocalPlayer.class, "hasEffect", boolean.class, Holder.class).with(LightHooks.class, "hasEffect"),
				Patch.method(LightTexture.class, "updateLightTexture", void.class, float.class)
						.wrap(GameRenderer.class, "getNightVisionScale", float.class, LivingEntity.class, float.class)
						.with(LightHooks.class, "nightVisionScale"),
				Patch.method(LightTexture.class, "updateLightTexture", void.class, float.class)
						.wrap(LocalPlayer.class, "getEffectBlendFactor", float.class, Holder.class, float.class)
						.with(LightHooks.class, "effectBlendFactor"),
				Patch.method(LightTexture.class, "updateLightTexture", void.class, float.class)
						.wrap(OptionInstance.class, "get", Object.class).with(LightHooks.class, "optionValue"),

				Patch.method(LocalPlayer.class, "aiStep", void.class)
						.wrap(Input.class, "sprint", boolean.class).with(PlayerHooks.class, "sprintKey"),
				Patch.method(LocalPlayer.class, "aiStep", void.class)
						.head().self().run(PlayerHooks.class, "beforeAiStep"),
				Patch.method(LocalPlayer.class, "aiStep", void.class)
						.returns().self().run(PlayerHooks.class, "afterAiStep"),
				Patch.method(LocalPlayer.class, "aiStep", void.class)
						.wrap(Abilities.class, "getFlyingSpeed", float.class).with(PlayerHooks.class, "flyingSpeed"),
				Patch.method(LocalPlayer.class, "onSyncedDataUpdated", void.class, EntityDataAccessor.class)
						.wrap(SoundManager.class, "play", SoundEngine.PlayResult.class, SoundInstance.class).with(PlayerHooks.class, "elytraSound"),
				Patch.method(Minecraft.class, "handleKeybinds", void.class)
						.wrap(Minecraft.class, "startAttack", boolean.class).with(PlayerHooks.class, "startAttack"),
				Patch.method(Minecraft.class, "handleKeybinds", void.class)
						.wrap(Minecraft.class, "startUseItem", void.class).with(PlayerHooks.class, "useItemKey"),
				Patch.method(Minecraft.class, "tick", void.class)
						.afterCall(GameRenderer.class, "pick", void.class, float.class).self().run(PlayerHooks.class, "afterPick"),
				Patch.method(Minecraft.class, "getMainRenderTarget", RenderTarget.class)
						.head().replace(PlayerHooks.class, "mainRenderTarget"),
				Patch.method(MobEffectFogEnvironment.class, "isApplicable", boolean.class, FogType.class, Entity.class)
						.head().self().replace(OverlayHooks.class, "effectFog"),
				Patch.method(MouseHandler.class, "turnPlayer", void.class, double.class)
						.head().self().run(PlayerHooks.class, "beforeTurnPlayer"),
				Patch.method(MouseHandler.class, "onScroll", void.class, long.class, double.class, double.class)
						.head().cancel(InputHooks.class, "scroll"),
				Patch.method(MouseHandler.class, "handleAccumulatedMovement", void.class)
						.head().run(PlayerHooks.class, "beforeMouseMovement"),
				Patch.method(MouseHandler.class, "turnPlayer", void.class, double.class)
						.wrap(LocalPlayer.class, "turn", void.class, double.class, double.class).with(PlayerHooks.class, "turn"),
				Patch.method(MultiPlayerGameMode.class, "attack", void.class, Player.class, Entity.class)
						.head().run(PlayerHooks.class, "beforeAttack"),
				Patch.method(Player.class, "entityInteractionRange", double.class)
						.returns().self().modify(PlayerHooks.class, "entityRange"),
				Patch.method(Player.class, "blockInteractionRange", double.class)
						.returns().self().modify(PlayerHooks.class, "blockRange"),
				Patch.method(Player.class, "isStayingOnGroundSurface", boolean.class)
						.returns().self().modify(PlayerHooks.class, "stayOnGround"),

				Patch.method(SectionCompiler.class, "compile", SectionCompiler.Results.class, SectionPos.class, RenderSectionRegion.class,
								VertexSorting.class, SectionBufferBuilderPack.class)
						.wrap(RenderSectionRegion.class, "getBlockState", BlockState.class, BlockPos.class).with(XrayHooks.class, "sectionBlock"),
				Patch.method(Block.class, "shouldRenderFace", boolean.class, BlockState.class, BlockState.class, Direction.class)
						.head().replace(XrayHooks.class, "renderFace"),
				Patch.method(Minecraft.class, "useAmbientOcclusion", boolean.class)
						.head().replace(XrayHooks.class, "ambientOcclusion"),
				Patch.method(LevelRenderer.class, "getLightColor", int.class, LevelRenderer.BrightnessGetter.class, BlockAndTintGetter.class,
								BlockState.class, BlockPos.class)
						.returns().modify(XrayHooks.class, "light"),

				Patch.method(ScreenEffectRenderer.class, "renderFire", void.class, PoseStack.class, MultiBufferSource.class, TextureAtlasSprite.class)
						.head().cancel(OverlayHooks.class, "hideFire"),
				Patch.method(ScreenEffectRenderer.class, "renderWater", void.class, Minecraft.class, PoseStack.class, MultiBufferSource.class)
						.head().cancel(OverlayHooks.class, "hideLiquid"),
				Patch.method(ScreenEffectRenderer.class, "displayItemActivation", void.class, ItemStack.class, RandomSource.class)
						.head().cancel(OverlayHooks.class, "hideItemActivation"),
				Patch.method(LiquidBlock.class, "getCollisionShape", VoxelShape.class, BlockState.class, BlockGetter.class, BlockPos.class,
								CollisionContext.class)
						.returns().modify(FluidHooks.class, "liquidShape"),
				Patch.method(FluidState.class, "entityInside", void.class, Level.class, BlockPos.class, Entity.class, InsideBlockEffectApplier.class)
						.head().self().cancel(FluidHooks.class, "fluidInside"),
				Patch.method(LivingEntity.class, "maxUpStep", float.class)
						.returns().self().modify(FluidHooks.class, "maxUpStep"),
				Patch.method(PowderSnowBlock.class, "canEntityWalkOnPowderSnow", boolean.class, Entity.class)
						.head().replace(FluidHooks.class, "walkOnPowderSnow"),
				Patch.method(AtmosphericFogEnvironment.class, "setupFog", void.class, FogData.class, Camera.class, ClientLevel.class, float.class,
								DeltaTracker.class)
						.returns().run(FogHooks.class, "afterAtmosphericFog"),
				Patch.method(WaterFogEnvironment.class, "setupFog", void.class, FogData.class, Camera.class, ClientLevel.class, float.class,
								DeltaTracker.class)
						.returns().run(FogHooks.class, "afterWaterFog"),
				Patch.method(EndFlashState.class, "getIntensity", float.class, float.class)
						.returns().modify(OverlayHooks.class, "endFlashIntensity"),
				Patch.method(EndFlashState.class, "flashStartedThisTick", boolean.class)
						.returns().modify(OverlayHooks.class, "endFlashStarted"),
				Patch.method(ToastManager.class, "addToast", void.class, Toast.class)
						.head().cancel(OverlayHooks.class, "hideToast"));
	}
}
