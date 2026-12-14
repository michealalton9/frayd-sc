package com.dev.client.gui;

import com.dev.Frayd;
import com.dev.client.FraydClient;
import com.dev.client.gui.component.ExordiumNotice;
import com.dev.client.gui.component.KeybindElement;
import com.dev.client.gui.component.NumberElement;
import com.dev.client.gui.component.TextFocus;
import com.dev.client.hook.Access;
import com.dev.client.module.ModuleManager;
import com.dev.client.module.render.WorldBuffers;
import com.dev.client.module.render.WorldClientUi;
import com.dev.client.module.render.WorldRenderTypes;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

public final class WorldUi {
	public static final Identifier TEXTURE = Frayd.id("world_ui");
	private static final double RANGE = 8.0;
	private static final double DISTANCE = 2.0;
	private static final double MIN_DISTANCE = 0.2;
	private static final double WALL_GAP = 0.05;
	private static final int OFF_SCREEN = -100_000;
	private static final double PUSH = 0.5;
	private static final int MAX_PUSHES = 8;
	private static final int SAMPLES_ACROSS = 12;
	private static final int SAMPLES_TALL = 8;

	private static ClickGuiScreen screen;
	private static boolean open;
	private static Vec3 center;
	private static Vec3 right;
	private static Vec3 up;
	private static Vec3 normal;
	private static double halfWidth;
	private static double halfHeight;
	private static boolean hovering;
	private static double pointerX = OFF_SCREEN;
	private static double pointerY = OFF_SCREEN;
	private static int heldButtons;
	private static TextureTarget target;
	private static GuiRenderState guiState;
	private static GuiRenderer guiRenderer;
	private static GuiGraphics graphics;
	private static PanelTexture texture;
	private static boolean ready;
	private static boolean drawing;
	private static boolean redirecting;

	private WorldUi() {
	}

	public static boolean enabled() {
		return ModuleManager.get(WorldClientUi.class).isEnabled();
	}

	public static boolean isOpen() {
		return open;
	}

	public static boolean isDrawing() {
		return drawing;
	}

	public static double pointerX() {
		return pointerX;
	}

	public static double pointerY() {
		return pointerY;
	}

	public static RenderTarget redirectTarget() {
		return redirecting ? target : null;
	}

	public static void toggle(Minecraft mc) {
		if (open) {
			close();
			return;
		}
		ExordiumNotice.menuOpened();
		open(mc, new ClickGuiScreen());
	}

	public static void tick(Minecraft mc) {
		if (enabled() && mc.screen instanceof ClickGuiScreen adopted && mc.player != null) {
			mc.setScreen(null);
			close();
			open(mc, adopted);
		}
		if (open && (!enabled() || mc.player == null || mc.level == null || mc.player.getEyePosition().distanceTo(center) > RANGE)) {
			close();
		}
	}

	public static void leave(Minecraft mc) {
		if (!open) {
			return;
		}
		if (mc.screen != null || mc.player == null) {
			close();
			return;
		}
		open = false;
		heldButtons = 0;
		hovering = false;
		ready = false;
		mc.setScreen(screen);
	}

	public static void close() {
		if (!open) {
			return;
		}
		open = false;
		if (heldButtons != 0) {
			screen.mouseReleased(new MouseButtonEvent(pointerX, pointerY, new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0)));
		}
		heldButtons = 0;
		hovering = false;
		ready = false;
		screen.removed();
	}

	private static void open(Minecraft mc, ClickGuiScreen opened) {
		if (mc.player == null || mc.level == null) {
			return;
		}
		screen = opened;
		Window window = mc.getWindow();
		screen.init(window.getGuiScaledWidth(), window.getGuiScaledHeight());
		place(mc);
		heldButtons = 0;
		ready = false;
		open = true;
	}

	private static void place(Minecraft mc) {
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		Vec3 forward = new Vec3(camera.forwardVector());
		double distance = DISTANCE;
		BlockHitResult wall = mc.level.clip(new ClipContext(eye, eye.add(forward.scale(DISTANCE)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
				mc.player));
		if (wall.getType() != HitResult.Type.MISS) {
			distance = Math.max(MIN_DISTANCE, wall.getLocation().distanceTo(eye) - WALL_GAP);
		}
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float fov = Access.getFov(mc.gameRenderer, camera, partialTick, true);
		Window window = mc.getWindow();
		halfHeight = distance * Math.tan(Math.toRadians(fov) / 2.0);
		halfWidth = halfHeight * window.getWidth() / Math.max(1, window.getHeight());
		center = eye.add(forward.scale(distance));
		right = new Vec3(camera.leftVector()).scale(-1.0);
		up = new Vec3(camera.upVector());
		normal = forward;
		for (int push = 0; push < MAX_PUSHES; push++) {
			Vec3 away = awayFromBlocks(mc.level);
			if (away == null) {
				return;
			}
			center = center.add(away);
		}
	}

	private static Vec3 awayFromBlocks(Level level) {
		Vec3 inside = Vec3.ZERO;
		int hits = 0;
		for (int i = 0; i <= SAMPLES_ACROSS; i++) {
			double x = (2.0 * i / SAMPLES_ACROSS - 1.0) * halfWidth;
			for (int j = 0; j <= SAMPLES_TALL; j++) {
				double y = (2.0 * j / SAMPLES_TALL - 1.0) * halfHeight;
				Vec3 offset = right.scale(x).add(up.scale(y));
				if (insideBlock(level, center.add(offset))) {
					inside = inside.add(offset);
					hits++;
				}
			}
		}
		if (hits == 0) {
			return null;
		}
		Vec3 toward = inside.lengthSqr() < 1.0E-6 ? normal : inside;
		return axisStep(toward.scale(-1.0));
	}

	private static boolean insideBlock(Level level, Vec3 point) {
		BlockPos pos = BlockPos.containing(point);
		VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
		if (shape.isEmpty()) {
			return false;
		}
		Vec3 local = point.subtract(pos.getX(), pos.getY(), pos.getZ());
		for (AABB box : shape.toAabbs()) {
			if (box.contains(local)) {
				return true;
			}
		}
		return false;
	}

	private static Vec3 axisStep(Vec3 direction) {
		double x = Math.abs(direction.x);
		double y = Math.abs(direction.y);
		double z = Math.abs(direction.z);
		if (y >= x && y >= z) {
			return new Vec3(0.0, Math.signum(direction.y) * PUSH, 0.0);
		}
		if (x >= z) {
			return new Vec3(Math.signum(direction.x) * PUSH, 0.0, 0.0);
		}
		return new Vec3(0.0, 0.0, Math.signum(direction.z) * PUSH);
	}

	private static void updatePointer(Minecraft mc) {
		hovering = false;
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		Vec3 look = new Vec3(camera.forwardVector());
		double facing = look.dot(normal);
		if (Math.abs(facing) < 1.0E-6) {
			return;
		}
		double distance = center.subtract(eye).dot(normal) / facing;
		if (distance <= 0.0) {
			return;
		}
		Vec3 hit = eye.add(look.scale(distance));
		Vec3 offset = hit.subtract(center);
		double x = offset.dot(right) / halfWidth;
		double y = offset.dot(up) / halfHeight;
		Window window = mc.getWindow();
		pointerX = (x + 1.0) / 2.0 * window.getGuiScaledWidth();
		pointerY = (1.0 - y) / 2.0 * window.getGuiScaledHeight();
		if (Math.abs(x) > 1.0 || Math.abs(y) > 1.0 || mc.level == null) {
			return;
		}
		BlockHitResult blocked = mc.level.clip(new ClipContext(eye, hit, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		hovering = blocked.getType() == HitResult.Type.MISS;
	}

	public static void beginGui(Minecraft mc) {
		if (!open || screen == null) {
			return;
		}
		if (guiRenderer == null) {
			guiState = new GuiRenderState();
			guiRenderer = new GuiRenderer(guiState, mc.renderBuffers().bufferSource(),
					mc.gameRenderer.getSubmitNodeStorage(), mc.gameRenderer.getFeatureRenderDispatcher(), List.of());
		}
		guiState.reset();
		Window window = mc.getWindow();
		if (screen.width != window.getGuiScaledWidth() || screen.height != window.getGuiScaledHeight()) {
			screen.resize(window.getGuiScaledWidth(), window.getGuiScaledHeight());
		}
		updatePointer(mc);
		boolean live = mc.screen == null && (hovering || heldButtons != 0);
		int mouseX = live ? (int) Math.floor(pointerX) : OFF_SCREEN;
		int mouseY = live ? (int) Math.floor(pointerY) : OFF_SCREEN;
		graphics = new GuiGraphics(mc, guiState, mouseX, mouseY);
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		drawing = true;
		try {
			screen.render(graphics, mouseX, mouseY, partialTick);
		} finally {
			drawing = false;
		}
	}

	public static void endFrame(Minecraft mc, GpuBufferSlice fog) {
		if (graphics == null) {
			return;
		}
		graphics = null;
		int width = mc.getWindow().getWidth();
		int height = mc.getWindow().getHeight();
		if (target == null) {
			target = new TextureTarget("Frayd 3D UI", width, height, true);
		} else if (target.width != width || target.height != height) {
			target.resize(width, height);
		}
		RenderSystem.getDevice().createCommandEncoder()
				.clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
		redirecting = true;
		try {
			guiRenderer.render(fog);
		} finally {
			redirecting = false;
		}
		guiRenderer.incrementFrameNumber();
		if (texture == null) {
			texture = new PanelTexture();
			mc.getTextureManager().register(TEXTURE, texture);
		}
		texture.show(target);
		ready = true;
	}

	public static void renderWorld(Minecraft mc) {
		if (!open || !ready || center == null) {
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().position();
		Vec3 across = right.scale(halfWidth);
		Vec3 tall = up.scale(halfHeight);
		VertexConsumer quads = WorldBuffers.get().getBuffer(WorldRenderTypes.WORLD_UI);
		PoseStack.Pose pose = WorldBuffers.pose();
		vertex(quads, pose, center.subtract(across).add(tall).subtract(camera), 0.0F, 1.0F);
		vertex(quads, pose, center.subtract(across).subtract(tall).subtract(camera), 0.0F, 0.0F);
		vertex(quads, pose, center.add(across).subtract(tall).subtract(camera), 1.0F, 0.0F);
		vertex(quads, pose, center.add(across).add(tall).subtract(camera), 1.0F, 1.0F);
	}

	private static void vertex(VertexConsumer quads, PoseStack.Pose pose, Vec3 position, float u, float v) {
		quads.addVertex(pose, (float) position.x, (float) position.y, (float) position.z).setUv(u, v).setColor(-1);
	}

	public static boolean keyPress(Minecraft mc, long window, int action, KeyEvent event) {
		if (!open || mc.screen != null || window != mc.getWindow().handle()) {
			return false;
		}
		if (action == GLFW.GLFW_RELEASE) {
			return TextFocus.isActive();
		}
		if (KeybindElement.handleKey(event.key())) {
			return true;
		}
		if (TextFocus.isActive()) {
			TextFocus.handleKey(event.key(), event.modifiers());
			return true;
		}
		if (event.key() == GLFW.GLFW_KEY_ESCAPE || FraydClient.isMenuKey(event)) {
			if (action == GLFW.GLFW_PRESS && (FraydClient.isMenuKey(event) || !ClickGuiScreen.back())) {
				close();
			}
			return true;
		}
		return NumberElement.handleKey(event.key());
	}

	public static boolean charTyped(Minecraft mc, long window, CharacterEvent event) {
		if (!open || mc.screen != null || window != mc.getWindow().handle() || !TextFocus.isActive()) {
			return false;
		}
		screen.charTyped(event);
		return true;
	}

	public static boolean mouseButton(Minecraft mc, long window, MouseButtonInfo info, int action) {
		if (!open || mc.screen != null || window != mc.getWindow().handle() || info.button() < 0 || info.button() > 7) {
			return false;
		}
		int bit = 1 << info.button();
		MouseButtonEvent event = new MouseButtonEvent(pointerX, pointerY, info);
		if (action == GLFW.GLFW_PRESS) {
			if (!hovering) {
				return false;
			}
			heldButtons |= bit;
			screen.mouseClicked(event, false);
			return true;
		}
		if ((heldButtons & bit) == 0) {
			return false;
		}
		heldButtons &= ~bit;
		screen.mouseReleased(event);
		return true;
	}

	public static boolean scroll(Minecraft mc, long window, double xOffset, double yOffset) {
		if (!open || mc.screen != null || window != mc.getWindow().handle() || !hovering) {
			return false;
		}
		screen.mouseScrolled(pointerX, pointerY, xOffset, yOffset);
		return true;
	}

	private static final class PanelTexture extends AbstractTexture {
		void show(TextureTarget shown) {
			this.texture = shown.getColorTexture();
			this.textureView = shown.getColorTextureView();
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}

		@Override
		public void close() {
		}
	}
}
