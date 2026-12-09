package com.g.lighthealth;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.ptr.PointerByReference;

/**
 * A see-through window laid over the game that Windows is told to leave out of screen capture
 * (SetWindowDisplayAffinity with WDA_EXCLUDEFROMCAPTURE). You see it, recordings and screenshares don't.
 * All Windows-only; never loaded anywhere else.
 */
final class WinWindow {
	@Structure.FieldOrder({"x", "y"})
	public static class POINT extends Structure { public int x, y; }
	@Structure.FieldOrder({"cx", "cy"})
	public static class SIZE extends Structure { public int cx, cy; }
	@Structure.FieldOrder({"left", "top", "right", "bottom"})
	public static class RECT extends Structure { public int left, top, right, bottom; }
	@Structure.FieldOrder({"op", "flags", "alpha", "format"})
	public static class BLEND extends Structure { public byte op, flags, alpha, format; }
	@Structure.FieldOrder({"biSize", "biWidth", "biHeight", "biPlanes", "biBitCount", "biCompression", "biSizeImage",
		"biXPelsPerMeter", "biYPelsPerMeter", "biClrUsed", "biClrImportant"})
	public static class BMIH extends Structure {
		public int biSize, biWidth, biHeight;
		public short biPlanes, biBitCount;
		public int biCompression, biSizeImage, biXPelsPerMeter, biYPelsPerMeter, biClrUsed, biClrImportant;
	}

	interface User32 extends Library {
		User32 I = Native.load("user32", User32.class);
		Pointer CreateWindowExW(int ex, WString cls, WString name, int style, int x, int y, int w, int h,
			Pointer parent, Pointer menu, Pointer inst, Pointer param);
		boolean DestroyWindow(Pointer h);
		boolean ShowWindow(Pointer h, int cmd);
		boolean SetWindowDisplayAffinity(Pointer h, int affinity);
		boolean GetClientRect(Pointer h, RECT r);
		boolean ClientToScreen(Pointer h, POINT p);
		boolean UpdateLayeredWindow(Pointer h, Pointer dstDc, POINT dst, SIZE size, Pointer srcDc, POINT src,
			int key, BLEND blend, int flags);
	}

	interface Gdi32 extends Library {
		Gdi32 I = Native.load("gdi32", Gdi32.class);
		Pointer CreateCompatibleDC(Pointer dc);
		Pointer CreateDIBSection(Pointer dc, BMIH bmi, int usage, PointerByReference bits, Pointer section, int offset);
		Pointer SelectObject(Pointer dc, Pointer obj);
		boolean DeleteObject(Pointer obj);
	}

	private Pointer owner, hwnd, memDc, bitmap, bits;
	private int bmpW, bmpH;
	private boolean shown;
	int clientW, clientH, originX, originY;

	static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase().contains("win");
	}

	/** Returns null on success, otherwise a short reason. */
	String create(long ownerHandle) {
		try {
			owner = new Pointer(ownerHandle);
			// WS_EX_LAYERED | TRANSPARENT (clicks pass through) | TOOLWINDOW (no taskbar) | NOACTIVATE
			int ex = 0x80000 | 0x20 | 0x80 | 0x08000000;
			hwnd = User32.I.CreateWindowExW(ex, new WString("Static"), new WString(""), 0x80000000, 0, 0, 1, 1,
				owner, null, null, null);
			if (hwnd == null) return "could not create the overlay window";
			// WDA_EXCLUDEFROMCAPTURE = 0x11 (Windows 10 version 2004 or newer)
			if (!User32.I.SetWindowDisplayAffinity(hwnd, 0x11)) {
				User32.I.DestroyWindow(hwnd);
				hwnd = null;
				return "this Windows version can't hide windows from capture (needs Windows 10 2004 or newer)";
			}
			memDc = Gdi32.I.CreateCompatibleDC(null);
			return memDc == null ? "could not create a drawing surface" : null;
		} catch (Throwable t) {
			return t.toString();
		}
	}

	/** Reads the game window's size and where it is on screen. */
	boolean measure() {
		RECT r = new RECT();
		if (!User32.I.GetClientRect(owner, r)) return false;
		POINT p = new POINT();
		if (!User32.I.ClientToScreen(owner, p)) return false;
		clientW = r.right - r.left;
		clientH = r.bottom - r.top;
		originX = p.x;
		originY = p.y;
		return clientW > 0 && clientH > 0;
	}

	/** Makes sure the bitmap matches the game window size. Returns true if it was (re)made. */
	boolean ensureBitmap() {
		if (bitmap != null && bmpW == clientW && bmpH == clientH) return false;
		if (bitmap != null) Gdi32.I.DeleteObject(bitmap);
		BMIH h = new BMIH();
		h.biSize = 40;
		h.biWidth = clientW;
		h.biHeight = -clientH; // top-down
		h.biPlanes = 1;
		h.biBitCount = 32;
		PointerByReference ref = new PointerByReference();
		bitmap = Gdi32.I.CreateDIBSection(memDc, h, 0, ref, null, 0);
		bits = ref.getValue();
		Gdi32.I.SelectObject(memDc, bitmap);
		bmpW = clientW;
		bmpH = clientH;
		return true;
	}

	/** Copies the changed rows to the bitmap and puts the window on screen. canvas is premultiplied ARGB. */
	void present(int[] canvas, int x0, int y0, int x1, int y1) {
		int w = x1 - x0;
		for (int y = y0; y < y1; y++) bits.write(((long) y * bmpW + x0) * 4L, canvas, y * bmpW + x0, w);
		POINT dst = new POINT();
		dst.x = originX + x0;
		dst.y = originY + y0;
		SIZE size = new SIZE();
		size.cx = w;
		size.cy = y1 - y0;
		POINT src = new POINT();
		src.x = x0;
		src.y = y0;
		BLEND blend = new BLEND();
		blend.op = 0;      // AC_SRC_OVER
		blend.alpha = (byte) 255;
		blend.format = 1;  // AC_SRC_ALPHA
		User32.I.UpdateLayeredWindow(hwnd, null, dst, size, memDc, src, 0, blend, 2);
		if (!shown) {
			User32.I.ShowWindow(hwnd, 4); // SW_SHOWNOACTIVATE
			shown = true;
		}
	}

	void hide() {
		if (shown) {
			User32.I.ShowWindow(hwnd, 0);
			shown = false;
		}
	}
}
