package com.g.lighthealth;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** GUI-space heart drawing for your own HUD and the menu preview. */
public final class HeartDrawer {
	private HeartDrawer() {}

	private static Identifier sprite(String name) {
		return Identifier.withDefaultNamespace("hud/heart/" + name);
	}


	/** Your own health bar, laid out like vanilla, with exact fills. */
	public static void drawHud(GuiGraphicsExtractor g, int x, int y, int rowHeight, float health, float max, float absorb, boolean hardcore) {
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

	/** Menu preview: hearts with the current settings, bottom-centred at (cx, bottomY). Returns the height used. */
	public static int drawPreview(GuiGraphicsExtractor g, LightHealthConfig cfg, float cx, float bottomY, float health, float max, float absorb, float sc) {
		int total = HeartMath.slots(max, absorb);
		int base = HeartMath.baseSlots(max);
		int perRowCfg = cfg.heartsPerRow;
		int perRow = Math.min(total, perRowCfg);
		int rows = (total + perRowCfg - 1) / perRowCfg;
		float step = 8f * cfg.spacing;
		float widthPx = (perRow - 1) * step + 9;

		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, bottomY);
		pose.scale(sc, sc);
		for (int k = 0; k < total; k++) {
			int i = cfg.leftOnTop ? total - 1 - k : k; // later = in front
			int hx = Math.round(-widthPx / 2f + (i % perRowCfg) * step);
			int hy = -(i / perRowCfg) * 10 - 9;
			g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container"), hx, hy, 9, 9);
			float fill = HeartMath.fill(i, health, max, absorb, cfg.exactOthers);
			if (fill <= 0f) continue;
			boolean gold = i >= base;
			if (!cfg.exactOthers && fill == 0.5f) {
				g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(gold ? "absorbing_half" : "half"), hx, hy, 9, 9);
			} else {
				cropped(g, sprite(gold ? "absorbing_full" : "full"), hx, hy, fill, -1);
			}
		}
		pose.popMatrix();
		return Math.round((rows * 10) * sc);
	}

	/** Draws a 9x9 sprite cropped from the left to the given fill. */
	private static void cropped(GuiGraphicsExtractor g, Identifier id, int x, int y, float fill, int argb) {
		int w = Math.max(0, Math.min(9, Math.round(HeartMath.cropPixels(fill))));
		if (w <= 0) return;
		// sprite is 9x9: draw the left w pixels of it
		g.blitSprite(RenderPipelines.GUI_TEXTURED, id, 9, 9, 0, 0, x, y, w, 9, argb);
	}
}
