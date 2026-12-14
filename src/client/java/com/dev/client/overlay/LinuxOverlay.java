package com.dev.client.overlay;

import com.mojang.blaze3d.platform.Window;
import com.mojang.logging.LogUtils;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.platform.unix.X11;
import com.sun.jna.platform.unix.X11.Display;
import com.sun.jna.platform.unix.X11.GC;
import com.sun.jna.platform.unix.X11.XImage;
import com.sun.jna.platform.unix.X11.XVisualInfo;
import com.sun.jna.ptr.IntByReference;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeX11;
import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class LinuxOverlay {
	private static final Logger LOGGER = LogUtils.getLogger();

	private static final int TRUE_COLOR = 4;
	private static final int INPUT_OUTPUT = 1;
	private static final int ALLOC_NONE = 0;
	private static final int Z_PIXMAP = 2;
	private static final long CW_BACK_PIXEL = 1L << 1;
	private static final long CW_BORDER_PIXEL = 1L << 3;
	private static final long CW_OVERRIDE_REDIRECT = 1L << 9;
	private static final long CW_COLORMAP = 1L << 13;
	private static final int SHAPE_INPUT = 2;
	private static final int SHAPE_SET = 0;
	private static final int UNSORTED = 0;
	private static final long FRAME_WAIT_MILLIS = 10;
	private static final long RAISE_MILLIS = 500;
	private static final long COMPOSITOR_CHECK_MILLIS = 1000;
	private static final int NONE = -1;

	private static final int MAX_ERRORS = 200;
	private static final String NO_COMPOSITOR = "StreamBypass needs a compositing window manager (turn on desktop effects or compositing).";
	private static final String[] ERROR_NAMES = {"Success", "BadRequest", "BadValue", "BadWindow", "BadPixmap", "BadAtom", "BadCursor",
			"BadFont", "BadMatch", "BadDrawable", "BadAccess", "BadAlloc", "BadColor", "BadGC", "BadIDChoice", "BadName", "BadLength",
			"BadImplementation"};
	private static final Map<Integer, Integer> ERROR_COUNTS = new ConcurrentHashMap<>();
	private static final X11.XErrorHandler ERROR_HANDLER = LinuxOverlay::onError;
	private static volatile Pointer ownDisplay;
	private static volatile int ownErrors;
	private static volatile String lastError;

	private static final Object LOCK = new Object();
	private static final Frame[] FRAMES = new Frame[2];
	private static Thread thread;
	private static volatile boolean stopping;
	private static volatile String problem;
	private static boolean handlerSet;
	private static int ready = NONE;
	private static int presenting = NONE;
	private static int lastWritten = NONE;

	private LinuxOverlay() {
	}

	static boolean isSupported() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getWindow() == null) {
			return true;
		}
		return isX11();
	}

	private static boolean isX11() {
		try {
			return GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_X11;
		} catch (Throwable e) {
			return false;
		}
	}

	static boolean isRunning() {
		Thread current = thread;
		return current != null && current.isAlive();
	}

	static String problem() {
		return problem;
	}

	static synchronized boolean start() {
		if (isRunning()) {
			return true;
		}
		Minecraft mc = Minecraft.getInstance();
		Window window = mc == null ? null : mc.getWindow();
		if (window == null) {
			return false;
		}
		if (!isX11()) {
			report("StreamBypass needs an X11 session on Linux (Wayland isn't supported).");
			return false;
		}
		long minecraftWindow = GLFWNativeX11.glfwGetX11Window(window.handle());
		if (minecraftWindow == 0) {
			return false;
		}
		synchronized (LOCK) {
			ready = NONE;
			presenting = NONE;
			lastWritten = NONE;
		}
		stopping = false;
		thread = new Thread(() -> run(minecraftWindow), "Frayd overlay");
		thread.setDaemon(true);
		thread.start();
		return true;
	}

	static synchronized void stop() {
		stopping = true;
		synchronized (LOCK) {
			LOCK.notifyAll();
		}
		if (thread != null) {
			try {
				thread.join(1000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			thread = null;
		}
		synchronized (LOCK) {
			FRAMES[0] = null;
			FRAMES[1] = null;
			ready = NONE;
			presenting = NONE;
		}
	}

	static void writeFrame(ByteBuffer pixels, int width, int height) {
		if (!isRunning()) {
			return;
		}
		Window window = Minecraft.getInstance().getWindow();
		boolean visible = GLFW.glfwGetWindowAttrib(window.handle(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE
				&& !window.isMinimized();
		int index;
		synchronized (LOCK) {
			index = presenting != NONE ? 1 - presenting : lastWritten == 0 ? 1 : 0;
			if (ready == index) {
				ready = NONE;
			}
		}
		Frame frame = FRAMES[index];
		if (frame == null || frame.width != width || frame.height != height) {
			frame = new Frame(width, height);
			FRAMES[index] = frame;
		}
		frame.fill(pixels);
		frame.visible = visible;
		synchronized (LOCK) {
			ready = index;
			lastWritten = index;
			LOCK.notifyAll();
		}
	}

	private static Frame take() throws InterruptedException {
		synchronized (LOCK) {
			if (ready == NONE && !stopping) {
				LOCK.wait(FRAME_WAIT_MILLIS);
			}
			if (ready == NONE || stopping) {
				return null;
			}
			presenting = ready;
			ready = NONE;
			return FRAMES[presenting];
		}
	}

	private static void presented() {
		synchronized (LOCK) {
			presenting = NONE;
		}
	}

	private static void run(long minecraftHandle) {
		X11 x11 = X11.INSTANCE;
		Display display = x11.XOpenDisplay(null);
		if (display == null) {
			report("Stream Bypass couldn't connect to the X server.");
			return;
		}
		ownDisplay = display.getPointer();
		ownErrors = 0;
		if (!handlerSet) {
			handlerSet = true;
			x11.XSetErrorHandler(ERROR_HANDLER);
		}
		try {
			int screen = x11.XDefaultScreen(display);
			X11.Atom compositor = x11.XInternAtom(display, "_NET_WM_CM_S" + screen, false);
			if (!hasCompositor(display, compositor)) {
				report(NO_COMPOSITOR);
				return;
			}
			XVisualInfo info = new XVisualInfo();
			if (X11Lib.Xlib.INSTANCE.XMatchVisualInfo(display, screen, 32, TRUE_COLOR, info) == 0) {
				report("Stream Bypass needs a 32-bit X11 visual, which this display doesn't have.");
				return;
			}
			X11.Window root = x11.XRootWindow(display, screen);
			X11Lib.WindowAttributes attributes = new X11Lib.WindowAttributes();
			attributes.colormap = new NativeLong(x11.XCreateColormap(display, root, info.visual, ALLOC_NONE).longValue());
			attributes.override_redirect = 1;
			long mask = CW_COLORMAP | CW_BORDER_PIXEL | CW_BACK_PIXEL | CW_OVERRIDE_REDIRECT;
			X11.Window overlay = X11Lib.Xlib.INSTANCE.XCreateWindow(display, root, 0, 0, 1, 1, 0, 32, INPUT_OUTPUT, info.visual,
					new NativeLong(mask), attributes);
			if (overlay == null || overlay.longValue() == 0) {
				report("Stream Bypass couldn't create its window.");
				return;
			}
			X11Lib.Xext.INSTANCE.XShapeCombineRectangles(display, overlay, SHAPE_INPUT, 0, 0, null, 0, SHAPE_SET, UNSORTED);
			GC gc = x11.XCreateGC(display, overlay, new NativeLong(0), null);
			x11.XSync(display, false);
			if (ownErrors > 0) {
				report("StreamBypass couldn't set up its Linux window (X11 " + lastError + "). Send the game log.");
				x11.XFreeGC(display, gc);
				x11.XDestroyWindow(display, overlay);
				return;
			}
			LOGGER.info("Stream Bypass: X11 overlay window 0x{} on visual 0x{} (depth {}), Minecraft window 0x{}, max request {} / {} bytes",
					Long.toHexString(overlay.longValue()), Long.toHexString(info.visualid.longValue()), info.depth,
					Long.toHexString(minecraftHandle), X11Lib.Xlib.INSTANCE.XMaxRequestSize(display).longValue() * 4,
					X11Lib.Xlib.INSTANCE.XExtendedMaxRequestSize(display).longValue() * 4);
			problem = null;
			try {
				loop(display, new X11.Window(minecraftHandle), root, overlay, gc, info, compositor);
			} finally {
				x11.XFreeGC(display, gc);
				x11.XDestroyWindow(display, overlay);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException | UnsatisfiedLinkError e) {
			LOGGER.error("Stream Bypass window stopped", e);
		} finally {
			ownDisplay = null;
			x11.XCloseDisplay(display);
		}
	}

	private static int onError(Display display, X11.XErrorEvent event) {
		Pointer raw = event.getPointer();
		int displayOffset = Native.POINTER_SIZE;
		int resourceOffset = displayOffset + Native.POINTER_SIZE;
		int serialOffset = resourceOffset + NativeLong.SIZE;
		int codeOffset = serialOffset + NativeLong.SIZE;
		Pointer source = raw.getPointer(displayOffset);
		long resource = NativeLong.SIZE == 8 ? raw.getLong(resourceOffset) : raw.getInt(resourceOffset) & 0xFFFFFFFFL;
		int code = raw.getByte(codeOffset) & 0xFF;
		int request = raw.getByte(codeOffset + 1) & 0xFF;
		int minor = raw.getByte(codeOffset + 2) & 0xFF;
		boolean own = source != null && source.equals(ownDisplay);
		String name = code < ERROR_NAMES.length ? ERROR_NAMES[code] : "error " + code;
		int count = ERROR_COUNTS.merge((own ? 1 << 16 : 0) | code << 8 | request, 1, Integer::sum);
		if (count == 1 || count == 10 || count == 100 || count % 1000 == 0) {
			LOGGER.warn("Stream Bypass: X11 {} on request {}.{} for 0x{} ({} connection), seen {} time(s)", name, request, minor,
					Long.toHexString(resource), own ? "overlay" : "game", count);
		}
		if (own) {
			lastError = name + " on request " + request;
			ownErrors++;
		}
		return 0;
	}

	private static void loop(Display display, X11.Window minecraft, X11.Window root, X11.Window overlay, GC gc, XVisualInfo info,
			X11.Atom compositor) throws InterruptedException {
		X11 x11 = X11.INSTANCE;
		IntByReference x = new IntByReference();
		IntByReference y = new IntByReference();
		X11.WindowByReference child = new X11.WindowByReference();
		XImage[] images = new XImage[2];
		Memory[] imageData = new Memory[2];
		boolean shown = false;
		boolean composited = true;
		int lastX = Integer.MIN_VALUE;
		int lastY = Integer.MIN_VALUE;
		int lastWidth = 0;
		int lastHeight = 0;
		long lastRaise = 0;
		long lastCheck = System.currentTimeMillis();
		try {
			while (!stopping) {
				long now = System.currentTimeMillis();
				if (now - lastCheck > COMPOSITOR_CHECK_MILLIS) {
					lastCheck = now;
					composited = hasCompositor(display, compositor);
					if (composited) {
						if (NO_COMPOSITOR.equals(problem)) {
							problem = null;
						}
					} else {
						report(NO_COMPOSITOR);
					}
				}
				Frame frame = take();
				if (frame == null) {
					continue;
				}
				boolean failed = ownErrors >= MAX_ERRORS;
				if (failed) {
					report("StreamBypass's Linux window keeps failing (X11 " + lastError + "), so its visuals are hidden. Send the game log.");
				}
				try {
					if (!frame.visible || !composited || failed) {
						if (shown) {
							x11.XUnmapWindow(display, overlay);
							x11.XFlush(display);
							shown = false;
						}
						continue;
					}
					int index = frame == FRAMES[0] ? 0 : 1;
					if (imageData[index] != frame.data) {
						if (images[index] != null) {
							x11.XFree(images[index].getPointer());
						}
						images[index] = x11.XCreateImage(display, info.visual, 32, Z_PIXMAP, 0, frame.data, frame.width, frame.height, 32,
								frame.width * 4);
						imageData[index] = frame.data;
					}
					if (images[index] == null) {
						continue;
					}
					x11.XTranslateCoordinates(display, minecraft, root, 0, 0, x, y, child);
					if (x.getValue() != lastX || y.getValue() != lastY || frame.width != lastWidth || frame.height != lastHeight) {
						lastX = x.getValue();
						lastY = y.getValue();
						lastWidth = frame.width;
						lastHeight = frame.height;
						X11Lib.Xlib.INSTANCE.XMoveResizeWindow(display, overlay, lastX, lastY, lastWidth, lastHeight);
					}
					x11.XPutImage(display, overlay, gc, images[index], 0, 0, 0, 0, frame.width, frame.height);
					if (!shown) {
						x11.XMapWindow(display, overlay);
						x11.XRaiseWindow(display, overlay);
						lastRaise = now;
						shown = true;
					} else if (now - lastRaise > RAISE_MILLIS) {
						x11.XRaiseWindow(display, overlay);
						lastRaise = now;
					}
					x11.XFlush(display);
				} finally {
					presented();
				}
			}
		} finally {
			for (XImage image : images) {
				if (image != null) {
					x11.XFree(image.getPointer());
				}
			}
		}
	}

	private static boolean hasCompositor(Display display, X11.Atom compositor) {
		X11.Window owner = X11Lib.Xlib.INSTANCE.XGetSelectionOwner(display, compositor);
		return owner != null && owner.longValue() != 0;
	}

	private static void report(String message) {
		if (!message.equals(problem)) {
			LOGGER.error(message);
		}
		problem = message;
	}

	private static final class Frame {
		private final Memory data;
		private final int width;
		private final int height;
		private boolean visible;

		private Frame(int width, int height) {
			this.width = width;
			this.height = height;
			this.data = new Memory((long) width * height * 4);
		}

		void fill(ByteBuffer pixels) {
			int stride = this.width * 4;
			ByteBuffer target = this.data.getByteBuffer(0, (long) stride * this.height);
			for (int row = 0; row < this.height; row++) {
				target.put(row * stride, pixels, (this.height - 1 - row) * stride, stride);
			}
		}
	}
}
