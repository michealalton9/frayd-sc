package com.dev.client.hook;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import com.dev.client.inject.Names;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Camera;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

public final class Access {
	private static final MethodHandle START_ATTACK = Names.method(Minecraft.class, "startAttack", boolean.class);
	private static final MethodHandle BACK_OFF_FROM_EDGE = Names.method(Entity.class, "maybeBackOffFromEdge", Vec3.class, Vec3.class, MoverType.class);
	private static final MethodHandle START_USE_ITEM = Names.method(Minecraft.class, "startUseItem", void.class);
	private static final MethodHandle RIGHT_CLICK_DELAY = Names.getter(Minecraft.class, "rightClickDelay");
	private static final MethodHandle CLICK_COUNT = Names.getter(KeyMapping.class, "clickCount");
	private static final MethodHandle ENSURE_CARRIED_ITEM = Names.method(MultiPlayerGameMode.class, "ensureHasSentCarriedItem", void.class);
	private static final MethodHandle SEND_SPRINTING = Names.method(LocalPlayer.class, "sendIsSprintingIfNeeded", void.class);
	private static final MethodHandle SET_Y_ROT_LAST = Names.setter(LocalPlayer.class, "yRotLast");
	private static final MethodHandle SET_X_ROT_LAST = Names.setter(LocalPlayer.class, "xRotLast");
	private static final MethodHandle GET_FOV = Names.method(GameRenderer.class, "getFov", float.class, Camera.class, float.class, boolean.class);
	private static final MethodHandle BOB_HURT = Names.method(GameRenderer.class, "bobHurt", void.class, PoseStack.class, float.class);
	private static final MethodHandle BOB_VIEW = Names.method(GameRenderer.class, "bobView", void.class, PoseStack.class, float.class);
	private static final MethodHandle RENDER_ARM_WITH_ITEM = Names.method(ItemInHandRenderer.class, "renderArmWithItem", void.class,
			AbstractClientPlayer.class, float.class, float.class, InteractionHand.class, float.class, ItemStack.class, float.class, PoseStack.class,
			SubmitNodeCollector.class, int.class);
	private static final MethodHandle SHOULD_RENDER_OUTLINE = Names.method(GameRenderer.class, "shouldRenderBlockOutline", boolean.class);
	private static final MethodHandle IS_IN_GROUND = Names.method(AbstractArrow.class, "isInGround", boolean.class);
	private static final MethodHandle SET_ON_GROUND = Names.setter(ServerboundMovePlayerPacket.class, "onGround");
	private static final MethodHandle SET_PACKET_Y = Names.setter(ServerboundMovePlayerPacket.class, "y");
	private static final MethodHandle ALL_MESSAGES = Names.getter(ChatComponent.class, "allMessages");
	private static final MethodHandle REFRESH_TRIMMED = Names.method(ChatComponent.class, "refreshTrimmedMessages", void.class);
	private static final MethodHandle SET_DETACHED = Names.setter(Camera.class, "detached");
	private static final MethodHandle SET_ROTATION = Names.method(Camera.class, "setRotation", void.class, float.class, float.class);
	private static final MethodHandle SET_POSITION = Names.method(Camera.class, "setPosition", void.class, Vec3.class);
	private static final MethodHandle ACCUMULATED_DX = Names.getter(MouseHandler.class, "accumulatedDX");
	private static final MethodHandle ACCUMULATED_DY = Names.getter(MouseHandler.class, "accumulatedDY");
	private static final MethodHandle SET_MOVE_VECTOR = Names.setter(ClientInput.class, "moveVector");
	private static final MethodHandle MOVE_VECTOR = Names.getter(ClientInput.class, "moveVector");
	private static final MethodHandle FOG_TYPE = Names.method(FogRenderer.class, "getFogType", FogType.class, Camera.class);
	private static final MethodHandle UPDATE_FOG_BUFFER = Names.method(FogRenderer.class, "updateBuffer", void.class,
			ByteBuffer.class, int.class, Vector4f.class, float.class, float.class, float.class, float.class, float.class, float.class);

	private static final MethodHandle LAYER_QUADS = Names.getter(ItemStackRenderState.LayerRenderState.class, "quads");
	private static final MethodHandle LAYER_TINTS = Names.getter(ItemStackRenderState.LayerRenderState.class, "tintLayers");
	private static final MethodHandle LAYER_RENDER_TYPE = Names.getter(ItemStackRenderState.LayerRenderState.class, "renderType");
	private static final MethodHandle LAYER_SPECIAL = Names.getter(ItemStackRenderState.LayerRenderState.class, "specialRenderer");

	private static final MethodHandle CREATE_BIOMES = Names.method(NoiseBasedChunkGenerator.class, "doCreateBiomes", void.class,
			Blender.class, RandomState.class, StructureManager.class, ChunkAccess.class);
	private static final MethodHandle FILL_NOISE = Names.method(NoiseBasedChunkGenerator.class, "doFill", ChunkAccess.class,
			Blender.class, StructureManager.class, RandomState.class, ChunkAccess.class, int.class, int.class);
	private static final MethodHandle FEATURES_PER_STEP = Names.getter(ChunkGenerator.class, "featuresPerStep");
	private static final MethodHandle TEMPLATE_NAME = Names.getter(TemplateStructurePiece.class, "templateName");
	private static final MethodHandle RENDER_TYPE_SETUP = Names.getter(RenderType.class, "state");
	private static final MethodHandle SETUP_TEXTURES = Names.getter(RenderSetup.class, "textures");
	private static MethodHandle bindingLocation;
	private static final MethodHandle SETUP_ROTATIONS = Names.method(LivingEntityRenderer.class, "setupRotations", void.class,
			LivingEntityRenderState.class, PoseStack.class, float.class, float.class);
	private static final MethodHandle RENDERER_SCALE = Names.method(LivingEntityRenderer.class, "scale", void.class,
			LivingEntityRenderState.class, PoseStack.class);

	private Access() {
	}

	public static Vec3 maybeBackOffFromEdge(Entity entity, Vec3 movement, MoverType type) {
		try {
			return (Vec3) BACK_OFF_FROM_EDGE.invokeExact(entity, movement, type);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static boolean startAttack(Minecraft mc) {
		try {
			return (boolean) START_ATTACK.invokeExact(mc);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void startUseItem(Minecraft mc) {
		try {
			START_USE_ITEM.invokeExact(mc);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static int rightClickDelay(Minecraft mc) {
		try {
			return (int) RIGHT_CLICK_DELAY.invokeExact(mc);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static int clickCount(KeyMapping key) {
		try {
			return (int) CLICK_COUNT.invokeExact(key);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void ensureHasSentCarriedItem(MultiPlayerGameMode gameMode) {
		try {
			ENSURE_CARRIED_ITEM.invokeExact(gameMode);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void sendIsSprintingIfNeeded(LocalPlayer player) {
		try {
			SEND_SPRINTING.invokeExact(player);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void setRotationLast(LocalPlayer player, float yRot, float xRot) {
		try {
			SET_Y_ROT_LAST.invokeExact(player, yRot);
			SET_X_ROT_LAST.invokeExact(player, xRot);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static float getFov(GameRenderer renderer, Camera camera, float partialTick, boolean useFovSetting) {
		try {
			return (float) GET_FOV.invokeExact(renderer, camera, partialTick, useFovSetting);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void bobHurt(GameRenderer renderer, PoseStack poseStack, float partialTick) {
		try {
			BOB_HURT.invokeExact(renderer, poseStack, partialTick);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void renderArmWithItem(ItemInHandRenderer renderer, AbstractClientPlayer player, float partialTick, float pitch,
			InteractionHand hand, float attack, ItemStack stack, float equip, PoseStack poseStack, SubmitNodeCollector collector, int light) {
		try {
			RENDER_ARM_WITH_ITEM.invokeExact(renderer, player, partialTick, pitch, hand, attack, stack, equip, poseStack, collector, light);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void bobView(GameRenderer renderer, PoseStack poseStack, float partialTick) {
		try {
			BOB_VIEW.invokeExact(renderer, poseStack, partialTick);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static boolean shouldRenderBlockOutline(GameRenderer renderer) {
		try {
			return (boolean) SHOULD_RENDER_OUTLINE.invokeExact(renderer);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static boolean isInGround(AbstractArrow arrow) {
		try {
			return (boolean) IS_IN_GROUND.invokeExact(arrow);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void setOnGround(ServerboundMovePlayerPacket packet, boolean onGround) {
		try {
			SET_ON_GROUND.invokeExact(packet, onGround);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void setPacketY(ServerboundMovePlayerPacket packet, double y) {
		try {
			SET_PACKET_Y.invokeExact(packet, y);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	@SuppressWarnings("unchecked")
	public static List<GuiMessage> allMessages(ChatComponent chat) {
		try {
			return (List<GuiMessage>) ALL_MESSAGES.invokeExact(chat);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void refreshTrimmedMessages(ChatComponent chat) {
		try {
			REFRESH_TRIMMED.invokeExact(chat);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void placeCamera(Camera camera, float yRot, float xRot, Vec3 position) {
		try {
			SET_DETACHED.invokeExact(camera, true);
			SET_ROTATION.invokeExact(camera, yRot, xRot);
			SET_POSITION.invokeExact(camera, position);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static boolean hasAccumulatedMouse(MouseHandler mouse) {
		try {
			return (double) ACCUMULATED_DX.invokeExact(mouse) != 0.0 || (double) ACCUMULATED_DY.invokeExact(mouse) != 0.0;
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static Vec2 moveVector(ClientInput input) {
		try {
			return (Vec2) MOVE_VECTOR.invokeExact(input);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void setMoveVector(ClientInput input, Vec2 moveVector) {
		try {
			SET_MOVE_VECTOR.invokeExact(input, moveVector);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static FogType fogType(FogRenderer renderer, Camera camera) {
		try {
			return (FogType) FOG_TYPE.invokeExact(renderer, camera);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void updateFogBuffer(FogRenderer renderer, ByteBuffer buffer, int offset, Vector4f color, float environmentalStart,
			float environmentalEnd, float renderDistanceStart, float renderDistanceEnd, float skyEnd, float cloudEnd) {
		try {
			UPDATE_FOG_BUFFER.invokeExact(renderer, buffer, offset, color, environmentalStart, environmentalEnd,
					renderDistanceStart, renderDistanceEnd, skyEnd, cloudEnd);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static boolean drawsQuads(ItemStackRenderState.LayerRenderState layer) {
		try {
			return (SpecialModelRenderer<?>) LAYER_SPECIAL.invokeExact(layer) == null && (RenderType) LAYER_RENDER_TYPE.invokeExact(layer) != null;
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	@SuppressWarnings("unchecked")
	public static List<BakedQuad> quads(ItemStackRenderState.LayerRenderState layer) {
		try {
			return (List<BakedQuad>) LAYER_QUADS.invokeExact(layer);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static int[] tints(ItemStackRenderState.LayerRenderState layer) {
		try {
			return (int[]) LAYER_TINTS.invokeExact(layer);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void createBiomes(NoiseBasedChunkGenerator generator, Blender blender, RandomState random, StructureManager structures,
			ChunkAccess chunk) {
		try {
			CREATE_BIOMES.invokeExact(generator, blender, random, structures, chunk);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static ChunkAccess fillNoise(NoiseBasedChunkGenerator generator, Blender blender, StructureManager structures, RandomState random,
			ChunkAccess chunk, int minCellY, int cellCountY) {
		try {
			return (ChunkAccess) FILL_NOISE.invokeExact(generator, blender, structures, random, chunk, minCellY, cellCountY);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void setupRotations(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float scale) {
		try {
			SETUP_ROTATIONS.invoke(renderer, state, poseStack, bodyRot, scale);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static void rendererScale(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderState state, PoseStack poseStack) {
		try {
			RENDERER_SCALE.invoke(renderer, state, poseStack);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static Identifier renderTypeTexture(RenderType type, String sampler) {
		try {
			Map<?, ?> textures = (Map<?, ?>) SETUP_TEXTURES.invoke((RenderSetup) RENDER_TYPE_SETUP.invoke(type));
			Object binding = textures.get(sampler);
			if (binding == null) {
				return null;
			}
			if (bindingLocation == null) {
				bindingLocation = Names.getter(binding.getClass(), "location");
			}
			return (Identifier) bindingLocation.invoke(binding);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	@SuppressWarnings("unchecked")
	public static List<FeatureSorter.StepFeatureData> featuresPerStep(ChunkGenerator generator) {
		try {
			return ((Supplier<List<FeatureSorter.StepFeatureData>>) (Supplier<?>) FEATURES_PER_STEP.invokeExact(generator)).get();
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	public static String templateName(TemplateStructurePiece piece) {
		try {
			return (String) TEMPLATE_NAME.invokeExact(piece);
		} catch (Throwable e) {
			throw rethrow(e);
		}
	}

	private static RuntimeException rethrow(Throwable e) {
		if (e instanceof RuntimeException runtime) {
			return runtime;
		}
		if (e instanceof Error error) {
			throw error;
		}
		return new IllegalStateException(e);
	}
}
