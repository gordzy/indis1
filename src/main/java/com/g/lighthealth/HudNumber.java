package com.g.lighthealth;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

/** The on-screen number: your health, the last thing you hit, or both (yours on the left). */
public final class HudNumber {
	private HudNumber() {}

	private static LivingEntity lastHit;

	public static void onHit(LivingEntity e) {
		lastHit = e;
	}

	/** The last thing you hit, if it's still loaded (in render distance). */
	public static LivingEntity target() {
		Minecraft mc = Minecraft.getInstance();
		if (lastHit == null || lastHit.isRemoved() || mc.level == null || lastHit.level() != mc.level) return null;
		return lastHit;
	}

	public static void render(GuiGraphicsExtractor g) {
		LightHealthConfig c = LightHealthConfig.get();
		Minecraft mc = Minecraft.getInstance();
		if (!c.enabled || c.hudMode == LightHealthConfig.HudMode.OFF || mc.player == null || mc.gui.hud.isHidden()) return;
		LivingEntity target = target();
		String self = null, other = null;
		int selfCol = 0, otherCol = 0;
		if (c.hudMode == LightHealthConfig.HudMode.SELF || c.hudMode == LightHealthConfig.HudMode.BOTH) {
			self = LightHealthConfig.format(mc.player.getHealth(), mc.player.getAbsorptionAmount());
			selfCol = c.numberColor(mc.player.getHealth(), mc.player.getMaxHealth(), mc.player.getAbsorptionAmount());
		}
		if ((c.hudMode == LightHealthConfig.HudMode.TARGET || c.hudMode == LightHealthConfig.HudMode.BOTH) && target != null) {
			other = LightHealthConfig.format(target.getHealth(), target.getAbsorptionAmount());
			otherCol = c.numberColor(target.getHealth(), target.getMaxHealth(), target.getAbsorptionAmount());
		}
		if (self == null && other == null) return;
		int x = Math.round(c.hudX * g.guiWidth());
		int y = Math.round(c.hudY * g.guiHeight());
		draw(g, c, x, y, c.hudScale, self, selfCol, other, otherCol);
	}

	/** Width in unscaled pixels for the given texts. */
	public static int width(Font f, String self, String other) {
		int w = 0;
		if (self != null) w += f.width(self) + 2;
		if (other != null) w += (self != null ? 10 : 0) + f.width(other) + 2;
		return w;
	}

	public static void draw(GuiGraphicsExtractor g, LightHealthConfig c, int x, int y, float scale,
			String self, int selfCol, String other, int otherCol) {
		Font f = Minecraft.getInstance().font;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		int cx = 0;
		if (self != null) cx = text(g, c, f, cx, self, selfCol) + 10;
		if (other != null) text(g, c, f, cx, other, otherCol);
		pose.popMatrix();
	}

	private static int text(GuiGraphicsExtractor g, LightHealthConfig c, Font f, int x, String s, int rgb) {
		int w = f.width(s);
		if (c.numberBackground) g.fill(x, 0, x + w + 2, 10, 0x40000000);
		g.text(f, s, x + 1, 1, 0xFF000000 | rgb, c.numberShadow);
		return x + w + 2;
	}
}
