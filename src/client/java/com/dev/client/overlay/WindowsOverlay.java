package com.dev.client.overlay;

import com.mojang.blaze3d.platform.Window;
import com.mojang.logging.LogUtils;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.GDI32;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.ATOM;
import com.sun.jna.platform.win32.WinDef.HBITMAP;
import com.sun.jna.platform.win32.WinDef.HDC;
import com.sun.jna.platform.win32.WinDef.HINSTANCE;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.POINT;
import com.sun.jna.platform.win32.WinGDI;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.PointerByReference;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.slf4j.Logger;

import java.nio.ByteBuffer;

final class WindowsOverlay {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String CLASS_NAME = "FraydOverlay";

	private static final int WS_POPUP = 0x80000000;
	private static final int WS_EX_TOPMOST = 0x00000008;
	private static final int WS_EX_TRANSPARENT = 0x00000020;
	private static final int WS_EX_TOOLWINDOW = 0x00000080;
	private static final int WS_EX_LAYERED = 0x00080000;
	private static final int WS_EX_NOACTIVATE = 0x08000000;
	private static final int EX_STYLE = WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_TOPMOST | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE;
	private static final int WDA_EXCLUDEFROMCAPTURE = 0x11;
	private static final int SW_HIDE = 0;
	private static final int SW_SHOWNOACTIVATE = 4;
	private static final int PM_REMOVE = 0x0001;
	private static final int ULW_ALPHA = 0x00000002;
	private static final byte AC_SRC_ALPHA = 1;
	private static final int DIB_RGB_COLORS = 0;
	private static final int ERROR_CLASS_ALREADY_EXISTS = 1410;
	private static final long FRAME_WAIT_MILLIS = 10;
	private static final int NONE = -1;

	private static final WinUser.WindowProc WINDOW_PROC = User32.INSTANCE::DefWindowProc;

	private static final Object LOCK = new Object();
	private static final Bitmap[] BITMAPS = new Bitmap[2];
	private static Thread thread;
	private static volatile boolean stopping;
	private static int ready = NONE;
	private static int presenting = NONE;
	private static int lastWritten = NONE;
	private static boolean warned;

	private WindowsOverlay() {
	}

	static boolean isRunning() {
		Thread current = thread;
		return current != null && current.isAlive();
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
		long minecraftWindow = GLFWNativeWin32.glfwGetWin32Window(window.handle());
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
			for (int i = 0; i < BITMAPS.length; i++) {
				if (BITMAPS[i] != null) {
					BITMAPS[i].close();
					BITMAPS[i] = null;
				}
			}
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
		Bitmap bitmap = BITMAPS[index];
		if (bitmap == null || bitmap.width != width || bitmap.height != height) {
			if (bitmap != null) {
				bitmap.close();
			}
			bitmap = Bitmap.create(width, height);
			BITMAPS[index] = bitmap;
			if (bitmap == null) {
				return;
			}
		}
		bitmap.fill(pixels);
		bitmap.visible = visible;
		synchronized (LOCK) {
			ready = index;
			lastWritten = index;
			LOCK.notifyAll();
		}
	}

	private static Bitmap take() throws InterruptedException {
		synchronized (LOCK) {
			if (ready == NONE && !stopping) {
				LOCK.wait(FRAME_WAIT_MILLIS);
			}
			if (ready == NONE || stopping) {
				return null;
			}
			presenting = ready;
			ready = NONE;
			return BITMAPS[presenting];
		}
	}

	private static void presented() {
		synchronized (LOCK) {
			presenting = NONE;
		}
	}

	private static void run(long minecraftHandle) {
		HWND minecraft = new HWND(new Pointer(minecraftHandle));
		HINSTANCE instance = Kernel32.INSTANCE.GetModuleHandle(null);
		WinUser.WNDCLASSEX windowClass = new WinUser.WNDCLASSEX();
		windowClass.hInstance = instance;
		windowClass.lpfnWndProc = WINDOW_PROC;
		windowClass.lpszClassName = CLASS_NAME;
		ATOM atom = User32.INSTANCE.RegisterClassEx(windowClass);
		if ((atom == null || atom.intValue() == 0) && Native.getLastError() != ERROR_CLASS_ALREADY_EXISTS) {
			warn("Couldn't register the Stream Bypass window class (error " + Native.getLastError() + ")");
			return;
		}
		HWND overlay = User32.INSTANCE.CreateWindowEx(EX_STYLE, CLASS_NAME, "", WS_POPUP, 0, 0, 1, 1,
				null, null, instance, null);
		if (overlay == null) {
			warn("Couldn't create the Stream Bypass window (error " + Native.getLastError() + ")");
			return;
		}
		HDC dc = null;
		try {
			if (!Win32.User.INSTANCE.SetWindowDisplayAffinity(overlay, WDA_EXCLUDEFROMCAPTURE)) {
				warn("Stream Bypass needs Windows 10 version 2004 or later to hide its window from capture (error "
						+ Native.getLastError() + "); its visuals stay hidden");
				return;
			}
			dc = GDI32.INSTANCE.CreateCompatibleDC(null);
			loop(minecraft, overlay, dc);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException e) {
			LOGGER.error("Stream Bypass window stopped", e);
		} finally {
			if (dc != null) {
				GDI32.INSTANCE.DeleteDC(dc);
			}
			User32.INSTANCE.DestroyWindow(overlay);
		}
	}

	private static void loop(HWND minecraft, HWND overlay, HDC dc) throws InterruptedException {
		WinUser.MSG message = new WinUser.MSG();
		WinUser.BLENDFUNCTION blend = new WinUser.BLENDFUNCTION();
		blend.SourceConstantAlpha = (byte) 255;
		blend.AlphaFormat = AC_SRC_ALPHA;
		POINT source = new POINT(0, 0);
		boolean shown = false;
		while (!stopping) {
			while (User32.INSTANCE.PeekMessage(message, null, 0, 0, PM_REMOVE)) {
				User32.INSTANCE.TranslateMessage(message);
				User32.INSTANCE.DispatchMessage(message);
			}
			Bitmap bitmap = take();
			if (bitmap == null) {
				continue;
			}
			try {
				if (!bitmap.visible) {
					if (shown) {
						User32.INSTANCE.ShowWindow(overlay, SW_HIDE);
						shown = false;
					}
					continue;
				}
				POINT origin = new POINT(0, 0);
				Win32.User.INSTANCE.ClientToScreen(minecraft, origin);
				WinUser.SIZE size = new WinUser.SIZE(bitmap.width, bitmap.height);
				HANDLE previous = GDI32.INSTANCE.SelectObject(dc, bitmap.handle);
				User32.INSTANCE.UpdateLayeredWindow(overlay, null, origin, size, dc, source, 0, blend, ULW_ALPHA);
				GDI32.INSTANCE.SelectObject(dc, previous);
				if (!shown) {
					User32.INSTANCE.ShowWindow(overlay, SW_SHOWNOACTIVATE);
					shown = true;
				}
			} finally {
				presented();
			}
		}
	}

	private static void warn(String message) {
		if (!warned) {
			warned = true;
			LOGGER.error(message);
		}
	}

	private static final class Bitmap {
		private final HBITMAP handle;
		private final Pointer bits;
		private final int width;
		private final int height;
		private boolean visible;

		private Bitmap(HBITMAP handle, Pointer bits, int width, int height) {
			this.handle = handle;
			this.bits = bits;
			this.width = width;
			this.height = height;
		}

		static Bitmap create(int width, int height) {
			WinGDI.BITMAPINFO info = new WinGDI.BITMAPINFO();
			info.bmiHeader.biWidth = width;
			info.bmiHeader.biHeight = height;
			info.bmiHeader.biPlanes = 1;
			info.bmiHeader.biBitCount = 32;
			info.bmiHeader.biCompression = WinGDI.BI_RGB;
			PointerByReference bits = new PointerByReference();
			HBITMAP handle = GDI32.INSTANCE.CreateDIBSection(null, info, DIB_RGB_COLORS, bits, null, 0);
			if (handle == null) {
				warn("Couldn't create the Stream Bypass bitmap (error " + Native.getLastError() + ")");
				return null;
			}
			return new Bitmap(handle, bits.getValue(), width, height);
		}

		void fill(ByteBuffer pixels) {
			int bytes = this.width * this.height * 4;
			this.bits.getByteBuffer(0, bytes).put(0, pixels, 0, bytes);
		}

		void close() {
			GDI32.INSTANCE.DeleteObject(this.handle);
		}
	}
}
