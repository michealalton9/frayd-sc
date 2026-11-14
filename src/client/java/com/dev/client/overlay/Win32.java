package com.dev.client.overlay;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.POINT;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

final class Win32 {
	private Win32() {
	}

	interface User extends StdCallLibrary {
		User INSTANCE = Native.load("user32", User.class, W32APIOptions.DEFAULT_OPTIONS);

		boolean SetWindowDisplayAffinity(HWND window, int affinity);

		boolean ClientToScreen(HWND window, POINT point);
	}

	interface Gdi extends StdCallLibrary {
		Gdi INSTANCE = Native.load("gdi32", Gdi.class, W32APIOptions.DEFAULT_OPTIONS);

		boolean GdiFlush();
	}
}
