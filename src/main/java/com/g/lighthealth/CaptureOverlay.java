package com.g.lighthealth;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFWNativeWin32;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the indicators in a separate see-through window that screen capture can't see (see WinWindow),
 * instead of inside the game. Looks the same to you; recordings and screenshares don't get it.
 * Everything is drawn on the CPU into a small bitmap, so there's no second OpenGL context to go wrong.
 */
public final class CaptureOverlay {
	private enum State { UNTRIED, READY, FAILED }

	private static State state = State.UNTRIED;
	private static WinWindow win;
	private static int[] canvas = new int[0];
	private static final List<Item> items = new ArrayList<>();
	private static final Map<Identifier, Tex> TEX = new HashMap<>();
	private static boolean swapRB;
	private static boolean swapChecked;
	private static Tex font;
	private static final int[] glyphW = new int[256];

	private static final Identifier HEART_CONTAINER = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/container.png");
	private static final Identifier HEART_FULL = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/full.png");
	private static final Identifier HEART_HALF = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/half.png");
	private static final Identifier HEART_ABSORB_FULL = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/absorbing_full.png");
	private static final Identifier HEART_ABSORB_HALF = Identifier.withDefaultNamespace("textures/gui/sprites/hud/heart/absorbing_half.png");
	private static final Identifier FONT = Identifier.withDefaultNamespace("textures/font/ascii.png");

	private CaptureOverlay() {}

	private static final class Tex {
		int w, h;
		int[] argb; // straight alpha
	}

	private static final class HeartOp {
		float x, y, w; // local px
		Tex tex;
	}

	private static final class Item {
		float depth;
		// hearts
		float hx, hy, hk;
		List<HeartOp> hearts;
		// number
		boolean hasNumber;
		float nx, ny, nk;
		String text;
		int rgb, alpha, bg;
		boolean shadow;
	}

	/** True when indicators should go to the hidden overlay instead of being drawn in-game. */
	public static boolean active() {
		if (!LightHealthConfig.get().hideFromCapture) return false;
		if (state == State.UNTRIED) init();
		return state == State.READY;
	}

	private static void init() {
		Minecraft mc = Minecraft.getInstance();
		String why;
		if (!WinWindow.isWindows()) {
			why = "hiding from recordings only works on Windows";
		} else {
			try {
				WinWindow w = new WinWindow();
				long hwnd = GLFWNativeWin32.glfwGetWin32Window(mc.getWindow().handle());
				why = hwnd == 0 ? "could not find the game window" : w.create(hwnd);
				if (why == null) win = w;
			} catch (Throwable t) {
				why = t.toString();
			}
		}
		if (why == null) {
			state = State.READY;
		} else {
			state = State.FAILED;
			System.err.println("[Popper's Health Indicators] Hide-from-recording unavailable: " + why);
			if (mc.player != null) {
				mc.player.displayClientMessage(Component.literal("[Indicators] Can't hide from recordings (" + why
					+ "). Showing them normally in-game instead."), false);
			}
		}
	}

	/** Lets the user retry after a failure (turning the setting off and on again). */
	public static void resetFailure() {
		if (state == State.FAILED) state = State.UNTRIED;
	}

	// ---------------------------------------------------------------- collecting

	/** Projects a world point to game-window pixels. Returns {x, y, pixelsPerWorldUnit} or null if behind the camera. */
	private static float[] project(CameraRenderState cam, double wx, double wy, double wz) {
		Minecraft mc = Minecraft.getInstance();
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		var gr = mc.gameRenderer;
		var access = (com.g.lighthealth.mixin.GameRendererAccess) gr;
		float fov = access.lighthealth$getFov(access.lighthealth$getMainCamera(), partial, true);
		int W = mc.getWindow().getWidth(), H = mc.getWindow().getHeight();
		float f = (float) ((H / 2.0) / Math.tan(Math.toRadians(fov) / 2.0));
		Vector3f v = new Vector3f((float) (wx - cam.pos.x), (float) (wy - cam.pos.y), (float) (wz - cam.pos.z));
		new Quaternionf(cam.orientation).conjugate().transform(v);
		float depth = -v.z;
		if (depth < 0.05f) return null;
		float u = f / depth;
		return new float[] {W / 2f + v.x * u, H / 2f - v.y * u, u, depth};
	}

	private static boolean blocked(CameraRenderState cam, double x, double y, double z) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return false;
		var hit = mc.level.clip(new ClipContext(cam.pos, new Vec3(x, y, z), ClipContext.Block.VISUAL,
			ClipContext.Fluid.NONE, mc.player));
		return hit.getType() != HitResult.Type.MISS;
	}

	public static void collect(net.minecraft.client.renderer.entity.state.LivingEntityRenderState state,
			CameraRenderState cam, IndicatorLayout l, LightHealthConfig cfg, float health, float max, float absorb,
			String text, double anchorY) {
		try {
			Item it = new Item();
			boolean any = false;

			if (l.showHearts) {
				double wy = state.y + anchorY + l.heartsBottom;
				float[] p = project(cam, state.x, wy, state.z);
				if (p != null && !blocked(cam, state.x, wy, state.z)) {
					it.hx = p[0] + (float) l.heartsCentreX * p[2];
					it.hy = p[1];
					it.hk = 0.025f * cfg.scale * p[2];
					it.depth = p[3];
					it.hearts = heartOps(cfg, health, max, absorb);
					any = it.hearts != null && !it.hearts.isEmpty();
				}
			}

			if (l.showNumber) {
				double wy = state.y + anchorY + l.numberTop;
				float[] p = project(cam, state.x, wy, state.z);
				if (p != null) {
					boolean hidden = blocked(cam, state.x, state.y + anchorY, state.z);
					boolean faint = hidden || state.isDiscrete;
					int rgb = cfg.numberColor(health, max, absorb);
					it.hasNumber = true;
					it.nx = p[0] + (float) l.numberLeft * p[2];
					it.ny = p[1];
					it.nk = 0.025f * cfg.numberScale * p[2]; // screen px per text pixel
					it.text = text;
					it.rgb = rgb;
					it.alpha = faint ? 0x20 : 0xFF;
					it.shadow = cfg.numberShadow && !faint;
					it.bg = cfg.numberBackground
						? (int) (Minecraft.getInstance().options.getBackgroundOpacity(0.25f) * 255f) : 0;
					if (!any) it.depth = p[3];
					any = true;
				}
			}
			if (any) items.add(it);
		} catch (Throwable t) {
			// never take the game down over a decoration
		}
	}

	private static List<HeartOp> heartOps(LightHealthConfig cfg, float health, float max, float absorb) {
		int total = HeartMath.slots(max, absorb);
		if (total <= 0) return null;
		int base = HeartMath.baseSlots(max);
		int perRowCfg = cfg.heartsPerRow;
		int perRow = Math.min(total, perRowCfg);
		float step = 8f * cfg.spacing;
		float widthPx = (perRow - 1) * step + 9;
		List<HeartOp> ops = new ArrayList<>();
		Tex container = tex(HEART_CONTAINER);
		for (int k = 0; k < total; k++) {
			int i = cfg.leftOnTop ? total - 1 - k : k;
			int col = i % perRowCfg;
			int row = i / perRowCfg;
			float x0 = -widthPx / 2.0f + col * step;
			float y0 = -(row * 10) - 9;
			HeartOp c = new HeartOp();
			c.x = x0; c.y = y0; c.w = 9f; c.tex = container;
			ops.add(c);
			float fill = HeartMath.fill(i, health, max, absorb, cfg.exactOthers);
			if (fill <= 0f) continue;
			boolean gold = i >= base;
			Identifier id = gold ? HEART_ABSORB_FULL : HEART_FULL;
			if (!cfg.exactOthers && fill == 0.5f) {
				id = gold ? HEART_ABSORB_HALF : HEART_HALF;
				fill = 1f;
			}
			HeartOp f = new HeartOp();
			f.x = x0; f.y = y0; f.w = HeartMath.cropPixels(fill); f.tex = tex(id);
			ops.add(f);
		}
		return ops;
	}

	// ---------------------------------------------------------------- drawing

	/** Called once per frame after everything else. Draws what was collected and shows or hides the window. */
	public static void flush() {
		try {
			if (state != State.READY) { items.clear(); return; }
			Minecraft mc = Minecraft.getInstance();
			boolean visible = LightHealthConfig.get().hideFromCapture && !items.isEmpty()
				&& (mc.screen == null || mc.screen instanceof ChatScreen);
			if (!visible || !win.measure()) { win.hide(); items.clear(); return; }
			if (win.ensureBitmap() || canvas.length != win.clientW * win.clientH) {
				canvas = new int[win.clientW * win.clientH];
			}
			float cs = win.clientW / (float) Math.max(1, mc.getWindow().getWidth());

			items.sort((a, b) -> Float.compare(b.depth, a.depth)); // far first
			minX = Integer.MAX_VALUE; minY = Integer.MAX_VALUE; maxX = -1; maxY = -1;
			for (Item it : items) draw(it, cs);

			if (maxX < minX || maxY < minY) {
				win.hide();
			} else {
				int x0 = Math.max(0, minX), y0 = Math.max(0, minY);
				int x1 = Math.min(win.clientW, maxX + 1), y1 = Math.min(win.clientH, maxY + 1);
				win.present(canvas, x0, y0, x1, y1);
				for (int y = y0; y < y1; y++) Arrays.fill(canvas, y * win.clientW + x0, y * win.clientW + x1, 0);
			}
		} catch (Throwable t) {
			System.err.println("[Popper's Health Indicators] Overlay failed, going back to in-game drawing: " + t);
			state = State.FAILED;
			try { if (win != null) win.hide(); } catch (Throwable ignored) {}
		} finally {
			items.clear();
		}
	}

	private static void draw(Item it, float cs) {
		if (it.hearts != null) {
			float k = it.hk * cs;
			for (HeartOp op : it.hearts) {
				region(op.tex, 0, 0, op.w, 9, it.hx * cs + op.x * k, it.hy * cs + op.y * k, k, -1, 255);
			}
		}
		if (it.hasNumber && it.text != null) {
			ensureFont();
			float k = it.nk * cs;
			float ox = it.nx * cs, oy = it.ny * cs;
			int width = textWidth(it.text);
			if (it.bg != 0) fill(ox - k, oy - k, ox + width * k, oy + 9 * k, it.bg);
			if (it.shadow) {
				int sh = ((it.rgb >> 2) & 0x3F3F3F);
				text(it.text, ox + k, oy + k, k, sh, it.alpha);
			}
			text(it.text, ox, oy, k, it.rgb, it.alpha);
		}
	}

	private static int textWidth(String s) {
		int w = 0;
		for (int i = 0; i < s.length(); i++) w += advance(s.charAt(i));
		return w;
	}

	private static int advance(char c) {
		if (c == ' ') return 4;
		if (c < 256 && glyphW[c] > 0) return glyphW[c] + 1;
		return 4;
	}

	private static void text(String s, float x, float y, float k, int rgb, int alpha) {
		if (font == null) return;
		float cx = x;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c < 256 && glyphW[c] > 0) {
				region(font, (c % 16) * 8, (c / 16) * 8, glyphW[c], 8, cx, y, k, rgb, alpha);
			}
			cx += advance(c) * k;
		}
	}

	private static void ensureFont() {
		if (font != null) return;
		font = tex(FONT);
		if (font == null) return;
		int cell = font.w / 16;
		if (cell != 8) { // unusual font pack; stick to the standard layout rather than guess
			font = null;
			return;
		}
		for (int c = 33; c < 256; c++) {
			int cx = (c % 16) * 8, cy = (c / 16) * 8, w = 0;
			for (int x = 0; x < 8; x++) {
				for (int y = 0; y < 8; y++) {
					if (cy + y < font.h && (font.argb[(cy + y) * font.w + cx + x] >>> 24) != 0) { w = x + 1; break; }
				}
			}
			glyphW[c] = w;
		}
	}

	private static int minX, minY, maxX, maxY;

	private static void fill(float x0, float y0, float x1, float y1, int alpha) {
		int ia = Math.max(0, Math.min(255, alpha));
		for (int py = Math.round(y0); py < Math.round(y1); py++) {
			for (int px = Math.round(x0); px < Math.round(x1); px++) put(px, py, 0, 0, 0, ia);
		}
	}

	/**
	 * Draws part of a texture, scaled with nearest sampling. tint -1 keeps the texture colours, otherwise the
	 * texture's alpha is painted in that colour (that's how font glyphs work). swF is the (fractional) source width.
	 */
	private static void region(Tex t, int sx0, int sy0, float swF, int sh, float dx, float dy, float k, int tint, int alpha) {
		if (t == null || k <= 0f) return;
		int swI = Math.max(1, (int) Math.ceil(swF));
		int px0 = (int) Math.floor(dx), px1 = (int) Math.ceil(dx + swF * k);
		int py0 = (int) Math.floor(dy), py1 = (int) Math.ceil(dy + sh * k);
		for (int py = py0; py < py1; py++) {
			int ty = Math.min(sh - 1, Math.max(0, (int) ((py + 0.5f - dy) / k)));
			for (int px = px0; px < px1; px++) {
				float u = (px + 0.5f - dx) / k;
				if (u < 0f || u >= swF) continue;
				int tx = Math.min(swI - 1, (int) u);
				int c = t.argb[(sy0 + ty) * t.w + sx0 + tx];
				int a = (c >>> 24) * alpha / 255;
				if (a == 0) continue;
				int rgb = tint == -1 ? c : tint;
				put(px, py, (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a);
			}
		}
	}

	private static void put(int px, int py, int r, int g, int b, int a) {
		if (px < 0 || py < 0 || px >= win.clientW || py >= win.clientH) return;
		int idx = py * win.clientW + px;
		int d = canvas[idx];
		int ia = 255 - a;
		int oa = a + (d >>> 24) * ia / 255;
		int or = r * a / 255 + ((d >> 16) & 255) * ia / 255;
		int og = g * a / 255 + ((d >> 8) & 255) * ia / 255;
		int ob = b * a / 255 + (d & 255) * ia / 255;
		canvas[idx] = (oa << 24) | (or << 16) | (og << 8) | ob;
		if (px < minX) minX = px;
		if (px > maxX) maxX = px;
		if (py < minY) minY = py;
		if (py > maxY) maxY = py;
	}

	// ---------------------------------------------------------------- textures

	private static Tex tex(Identifier id) {
		Tex cached = TEX.get(id);
		if (cached != null) return cached;
		try {
			var res = Minecraft.getInstance().getResourceManager().getResource(id);
			if (res.isEmpty()) return null;
			try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
				if (!swapChecked) { // NativeImage hands back ABGR or ARGB depending on version; work out which from a red heart
					swapChecked = true;
					swapRB = false;
					if (id.equals(HEART_FULL)) {
						for (int y = 0; y < img.getHeight(); y++) {
							for (int x = 0; x < img.getWidth(); x++) {
								int p = img.getPixel(x, y);
								if ((p >>> 24) > 200) {
									int lo = p & 255, hi = (p >> 16) & 255; // red is lo if ABGR
									if (lo != hi) { swapRB = lo < hi; y = img.getHeight(); break; }
								}
							}
						}
					}
				}
				Tex t = new Tex();
				t.w = img.getWidth();
				t.h = img.getHeight();
				t.argb = new int[t.w * t.h];
				for (int y = 0; y < t.h; y++) {
					for (int x = 0; x < t.w; x++) {
						int p = img.getPixel(x, y);
						int a = p >>> 24, lo = p & 255, mid = (p >> 8) & 255, hi = (p >> 16) & 255;
						int r = swapRB ? hi : lo, b = swapRB ? lo : hi;
						t.argb[y * t.w + x] = (a << 24) | (r << 16) | (mid << 8) | b;
					}
				}
				TEX.put(id, t);
				return t;
			}
		} catch (Throwable e) {
			return null;
		}
	}
}
