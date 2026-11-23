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

	// Number
	public boolean numberAbove = false;
	public boolean numberBackground = true;
	public boolean numberShadow = true;
	public boolean gradientNumber = true;
	public String gradientColors = DEFAULT_GRADIENT;
	public String absorptionColor = DEFAULT_ABSORPTION;

	// Mobs
	public boolean showMobs = true;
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
		heartsPerRow = Math.max(1, Math.min(100, heartsPerRow));
	}

	public boolean isMobShown(String id) {
		Boolean o = mobOverrides.get(id);
		return o != null ? o : showMobs;
	}

	public int[] gradientStops() {
		if (!gradientColors.equals(stopsSource)) {
			List<Integer> list = new ArrayList<>();
			for (String part : gradientColors.split("[,\\s]+")) {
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

	/** Number colour: absorption colour while they have any absorption, otherwise the health gradient. */
	public int numberColor(float health, float max, float absorb) {
		if (!gradientNumber) return 0xFFFFFF;
		if (HeartMath.absorb(absorb) > 0f) return absorptionRgb();
		return HeartMath.gradient(health / Math.max(1f, max), gradientStops());
	}
}
