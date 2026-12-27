package com.g.lighthealth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All settings for Popper's Health Indicators. Saved to config/lighthealth.json. */
public final class LightHealthConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("lighthealth.json");

	public static final String DEFAULT_GRADIENT = "FF3B30,FF9500,34C759";
	public static final String DEFAULT_ABSORPTION = "FFD60A";

	// General
	public boolean enabled = true;
	public boolean showHearts = true;
	public boolean showNumber = false;
	public boolean showInvisible = false;
	public boolean hideBelowName = false;
	public boolean exactSelf = false;

	// Hearts
	public float height = 0.0f;
	public float scale = 1.0f;
	public float spacing = 1.0f;
	public int heartsPerRow = 10;
	public boolean exactOthers = false;
	/** When hearts overlap (low spacing), the left heart draws in front of the one to its right. */
	public boolean leftOnTop = true;

	// Number
	public enum NumberPos {
		ABOVE_NAME("Above name"), LEFT_OF_NAME("Left of name"), RIGHT_OF_NAME("Right of name"),
		ABOVE_HEARTS("Above hearts"), LEFT_OF_HEARTS("Left of hearts"), RIGHT_OF_HEARTS("Right of hearts");
		public final String label;
		NumberPos(String l) { label = l; }
		public boolean besideHearts() { return this == LEFT_OF_HEARTS || this == RIGHT_OF_HEARTS; }
		public boolean besideName() { return this == LEFT_OF_NAME || this == RIGHT_OF_NAME; }
		public boolean needsHearts() { return this == ABOVE_HEARTS || besideHearts(); }
		public boolean left() { return this == LEFT_OF_NAME || this == LEFT_OF_HEARTS; }
	}
	public NumberPos numberPos = NumberPos.ABOVE_NAME;
	/** 0.5 to 2.0, 1.0 = name-tag size. */
	public float numberScale = 1.0f;
	/** Number beside the hearts or name: centre the whole group instead of keeping the hearts centred. */
	public boolean centreWithNumber = true;
	public boolean numberBackground = true;
	public boolean numberShadow = true;
	public boolean gradientNumber = true;
	public String gradientColors = DEFAULT_GRADIENT;
	public String absorptionColor = DEFAULT_ABSORPTION;

	/** Extra gap between the name and a number beside it, in name-tag pixels (helps clear client icons). */
	public float nameGap = 2f;

	/** Predictive health: work out other players' health ourselves instead of trusting the server. */
	public boolean predictive = false;
	/** Include natural regeneration (hunger/saturation) in the prediction. */
	public boolean predictRegen = true;
	/** Testing: show the server's real health normally and the predicted bar above it. */
	public boolean predictDual = false;
	/** Warn when the last player you hit unloads. */
	public boolean predictWarn = true;

	// On-screen number
	public enum HudMode {
		OFF("Off"), SELF("You"), TARGET("Last hit"), BOTH("You + last hit");
		public final String label;
		HudMode(String l) { label = l; }
	}
	public HudMode hudMode = HudMode.OFF;
	/** Top-left of the on-screen number, as a fraction of the screen. */
	public float hudX = 0.52f;
	public float hudY = 0.55f;
	public float hudScale = 1.5f;

	// Mobs
	public boolean showMobs = true;
	public boolean mobHearts = true;
	public boolean mobNumber = true;
	public Map<String, Boolean> mobOverrides = new HashMap<>();

	private static LightHealthConfig instance = new LightHealthConfig();
	private transient int[] stopsCache;
	private transient String stopsSource;

	public static LightHealthConfig get() {
		return instance;
	}

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				LightHealthConfig loaded = GSON.fromJson(Files.readString(FILE), LightHealthConfig.class);
				if (loaded != null) instance = loaded;
			}
		} catch (Exception e) {
			System.err.println("[Popper's Health Indicators] Could not read config, using defaults: " + e);
		}
		if (instance.mobOverrides == null) instance.mobOverrides = new HashMap<>();
		if (instance.gradientColors == null || instance.gradientColors.isBlank()) instance.gradientColors = DEFAULT_GRADIENT;
		if (instance.absorptionColor == null) instance.absorptionColor = DEFAULT_ABSORPTION;
		if (instance.numberPos == null) instance.numberPos = NumberPos.ABOVE_NAME;
		if (instance.hudMode == null) instance.hudMode = HudMode.OFF;
		save();
	}

	public static void save() {
		try {
			instance.clamp();
			Files.writeString(FILE, GSON.toJson(instance));
		} catch (Exception e) {
			System.err.println("[Popper's Health Indicators] Could not save config: " + e);
		}
	}

	public static void reset() {
		instance = new LightHealthConfig();
		save();
	}

	public void clamp() {
		scale = Math.max(0.1f, Math.min(1.5f, scale));
		height = Math.max(-5.0f, Math.min(5.0f, height));
		spacing = Math.max(0.0f, Math.min(1.5f, spacing));
		heartsPerRow = Math.max(10, Math.min(50, heartsPerRow));
		numberScale = Math.max(0.5f, Math.min(2.0f, numberScale));
		hudScale = Math.max(0.5f, Math.min(4.0f, hudScale));
		nameGap = Math.max(0f, Math.min(40f, nameGap));
		hudX = Math.max(0f, Math.min(1f, hudX));
		hudY = Math.max(0f, Math.min(1f, hudY));
	}

	public boolean isMobShown(String id) {
		Boolean o = mobOverrides.get(id);
		return o != null ? o : showMobs;
	}

	public int[] gradientStops() {
		if (!gradientColors.equals(stopsSource)) {
			List<Integer> list = new ArrayList<>();
			for (String part : gradientColors.split("[,\\s]+")) {
				if (list.size() >= 10) break;
				Integer c = parseHex(part);
				if (c != null) list.add(c);
			}
			if (list.isEmpty()) list.add(0x34C759);
			stopsCache = list.stream().mapToInt(Integer::intValue).toArray();
			stopsSource = gradientColors;
		}
		return stopsCache;
	}

	public void setGradientStops(int[] stops) {
		StringBuilder sb = new StringBuilder();
		for (int c : stops) {
			if (sb.length() > 0) sb.append(',');
			sb.append(String.format("%06X", c & 0xFFFFFF));
		}
		gradientColors = sb.toString();
	}

	public int absorptionRgb() {
		Integer c = parseHex(absorptionColor);
		return c != null ? c : 0xFFD60A;
	}

	public static Integer parseHex(String s) {
		if (s == null) return null;
		s = s.trim().replace("#", "");
		if (!s.matches("[0-9a-fA-F]{6}")) return null;
		return Integer.parseInt(s, 16);
	}

	/** The number position actually used: hearts-relative positions fall back to above the name when hearts are off. */
	public NumberPos effectiveNumberPos(boolean hearts) {
		return (!hearts && numberPos.needsHearts()) ? NumberPos.ABOVE_NAME : numberPos;
	}

	public static String format(float health, float absorb) {
		return String.format("%.2f", health + HeartMath.absorb(absorb));
	}

	/** Number colour: absorption colour while they have any absorption, otherwise the health gradient. */
	public int numberColor(float health, float max, float absorb) {
		if (!gradientNumber) return 0xFFFFFF;
		if (HeartMath.absorb(absorb) > 0f) return absorptionRgb();
		return HeartMath.gradient(health / Math.max(1f, max), gradientStops());
	}
}
