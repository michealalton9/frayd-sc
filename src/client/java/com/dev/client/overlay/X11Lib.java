package com.dev.client.overlay;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeLong;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.unix.X11.Atom;
import com.sun.jna.platform.unix.X11.Display;
import com.sun.jna.platform.unix.X11.Visual;
import com.sun.jna.platform.unix.X11.Window;
import com.sun.jna.platform.unix.X11.XVisualInfo;

final class X11Lib {
	private X11Lib() {
	}

	interface Xlib extends Library {
		Xlib INSTANCE = Native.load("X11", Xlib.class);

		Window XCreateWindow(Display display, Window parent, int x, int y, int width, int height, int borderWidth, int depth,
				int windowClass, Visual visual, NativeLong valueMask, WindowAttributes attributes);

		Window XGetSelectionOwner(Display display, Atom selection);

		int XMatchVisualInfo(Display display, int screen, int depth, int visualClass, XVisualInfo info);

		int XMoveResizeWindow(Display display, Window window, int x, int y, int width, int height);

		NativeLong XMaxRequestSize(Display display);

		NativeLong XExtendedMaxRequestSize(Display display);
	}

	interface Xext extends Library {
		Xext INSTANCE = Native.load("Xext", Xext.class);

		void XShapeCombineRectangles(Display display, Window window, int kind, int x, int y, Pointer rectangles, int count, int operation,
				int ordering);
	}

	@Structure.FieldOrder({"background_pixmap", "background_pixel", "border_pixmap", "border_pixel", "bit_gravity", "win_gravity",
			"backing_store", "backing_planes", "backing_pixel", "save_under", "event_mask", "do_not_propagate_mask", "override_redirect",
			"colormap", "cursor"})
	public static class WindowAttributes extends Structure {
		public NativeLong background_pixmap = new NativeLong(0);
		public NativeLong background_pixel = new NativeLong(0);
		public NativeLong border_pixmap = new NativeLong(0);
		public NativeLong border_pixel = new NativeLong(0);
		public int bit_gravity;
		public int win_gravity;
		public int backing_store;
		public NativeLong backing_planes = new NativeLong(0);
		public NativeLong backing_pixel = new NativeLong(0);
		public int save_under;
		public NativeLong event_mask = new NativeLong(0);
		public NativeLong do_not_propagate_mask = new NativeLong(0);
		public int override_redirect;
		public NativeLong colormap = new NativeLong(0);
		public NativeLong cursor = new NativeLong(0);
	}
}
