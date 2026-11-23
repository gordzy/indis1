package com.g.lighthealth;

import net.minecraft.util.Mth;

/** Works out what each heart slot shows. Shared by the world hearts, the menu preview and your own HUD. */
public final class HeartMath {
	private HeartMath() {}

	/** Heart art covers pixels 1..8 of the 9px sprite, so partial fills are cropped inside that range. */
	public static float cropPixels(float fill) {
		if (fill <= 0f) return 0f;
		if (fill >= 1f) return 9f;
		return 1f + 7f * fill;
	}

	/** Number of heart slots: max health hearts plus absorption hearts. */
	public static int slots(float max, float absorb) {
		return Mth.ceil(max / 2f) + Mth.ceil(absorb(absorb) / 2f);
	}

	public static int baseSlots(float max) {
		return Mth.ceil(max / 2f);
	}

	/** Tiny leftover absorption (under a quarter heart) is treated as none. */
	public static float absorb(float a) {
		return a < 0.5f ? 0f : a;
	}

	/**
	 * Fill for slot i (0..1). Exact: 1 HP = half a heart, 0.4 HP = 40% of the half.
	 * Vanilla: any amount in a half rounds up to that half, like the normal HUD.
	 */
	public static float fill(int i, float health, float max, float absorb, boolean exact) {
		int base = baseSlots(max);
		float amount;
		if (i < base) {
			amount = Math.min(health, max) - i * 2f;
		} else {
			amount = absorb(absorb) - (i - base) * 2f;
		}
		if (amount <= 0f) return 0f;
		if (exact) return Math.min(1f, amount / 2f);
		return amount > 1f ? 1f : 0.5f;
	}

	/** Colour for a health fraction using the gradient stops (low -> high). */
	public static int gradient(float frac, int[] stops) {
		if (stops.length == 0) return 0xFFFFFF;
		if (stops.length == 1) return stops[0];
		frac = Mth.clamp(frac, 0f, 1f);
		float pos = frac * (stops.length - 1);
		int a = Math.min((int) pos, stops.length - 2);
		float t = pos - a;
		int c1 = stops[a], c2 = stops[a + 1];
		int r = (int) Mth.lerp(t, (c1 >> 16) & 255, (c2 >> 16) & 255);
		int g = (int) Mth.lerp(t, (c1 >> 8) & 255, (c2 >> 8) & 255);
		int b = (int) Mth.lerp(t, c1 & 255, c2 & 255);
		return (r << 16) | (g << 8) | b;
	}

	public static String number(float health, float absorb) {
		String s = String.format("%.2f", health);
		if (absorb(absorb) > 0f) s += " +" + String.format("%.2f", absorb);
		return s;
	}
}
