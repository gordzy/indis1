package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** GUI-space heart drawing for your own HUD and the menu preview. */
public final class HeartDrawer {
	private HeartDrawer() {}

	private static Identifier sprite(String name) {
		return Identifier.withDefaultNamespace("hud/heart/" + name);
	}

	private static final Identifier WHITE = Identifier.fromNamespaceAndPath("lighthealth", "heart_white");

	/** Your own health bar, laid out like vanilla, with exact fills. */
	public static void drawHud(GuiGraphics g, int x, int y, int rowHeight, float health, float max, float absorb, boolean hardcore) {
		int total = HeartMath.slots(max, absorb);
		int base = HeartMath.baseSlots(max);
		for (int i = total - 1; i >= 0; i--) {
			int hx = x + (i % 10) * 8;
			int hy = y - (i / 10) * rowHeight;
			g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(hardcore ? "container_hardcore" : "container"), hx, hy, 9, 9);
			float fill = HeartMath.fill(i, health, max, absorb, true);
			if (fill <= 0f) continue;
			boolean gold = i >= base;
			String name = gold ? (hardcore ? "absorbing_hardcore_full" : "absorbing_full") : (hardcore ? "hardcore_full" : "full");
			cropped(g, sprite(name), hx, hy, fill, -1);
		}
	}

	/** Menu preview: a row of hearts with the current settings. */
	public static void drawPreview(GuiGraphics g, LightHealthConfig cfg, int cx, int y, float health, float max, float absorb) {
		int total = HeartMath.slots(max, absorb);
		int base = HeartMath.baseSlots(max);
		int perRow = Math.min(total, 10);
		float step = 8f * cfg.spacing;
		float widthPx = (perRow - 1) * step + 9;
		int tint = HeartMath.gradient(health / max, cfg.gradientStops());

		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, y);
		pose.scale(cfg.scale * 1.5f, cfg.scale * 1.5f);
		for (int i = 0; i < total; i++) {
			int hx = Math.round(-widthPx / 2f + (i % 10) * step);
			int hy = -(i / 10) * 9;
			g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container"), hx, hy, 9, 9);
			float fill = HeartMath.fill(i, health, max, absorb, cfg.exactOthers);
			if (fill <= 0f) continue;
			boolean gold = i >= base;
			if (cfg.gradientHearts) {
				cropped(g, WHITE, hx, hy, fill, 0xFF000000 | (gold ? cfg.absorptionRgb() : tint));
			} else {
				cropped(g, sprite(gold ? "absorbing_full" : "full"), hx, hy, fill, -1);
			}
		}
		pose.popMatrix();
	}

	/** Draws a 9x9 sprite cropped from the left to the given fill. */
	private static void cropped(GuiGraphics g, Identifier id, int x, int y, float fill, int argb) {
		int w = Math.max(0, Math.min(9, Math.round(HeartMath.cropPixels(fill))));
		if (w <= 0) return;
		// sprite is 9x9: draw the left w pixels of it
		g.blitSprite(RenderPipelines.GUI_TEXTURED, id, 9, 9, 0, 0, x, y, w, 9, argb);
	}
}
