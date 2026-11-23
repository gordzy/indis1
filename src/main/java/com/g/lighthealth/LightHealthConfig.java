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

	public enum Mode { HEARTS, NUMBER }

	public boolean enabled = true;
	/** HEARTS above the name, or NUMBER below the name. */
	public Mode mode = Mode.HEARTS;
	/** Extra height in blocks on top of the automatic position. */
	public float height = 0.0f;
	/** 0.1 to 1.5. */
	public float scale = 1.0f;
	/** Gap between hearts, 0 to 1.5. */
	public float spacing = 1.0f;
	/** Show invisible entities that are glowing or wearing armour. Fully invisible ones never show. */
	public boolean showInvisible = false;
	public boolean hideBelowName = false;
	public boolean showMobs = true;
	public Map<String, Boolean> mobOverrides = new HashMap<>();

	/** Exact health fill on other players' and mobs' hearts. */
	public boolean exactOthers = false;
	/** Exact health fill on your own HUD health bar. */
	public boolean exactSelf = false;

	/** Colour the hearts with the gradient instead of vanilla red. */
	public boolean gradientHearts = false;
	/** Colour the number with the gradient instead of white. */
	public boolean gradientNumber = true;
	/** Gradient stops from low health to full health, as hex. */
	public String gradientColors = "FF3B30,FFD60A,34C759";
	public String absorptionColor = "FFD60A";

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
		if (instance.mode == null) instance.mode = Mode.HEARTS;
		if (instance.gradientColors == null) instance.gradientColors = "FF3B30,FFD60A,34C759";
		if (instance.absorptionColor == null) instance.absorptionColor = "FFD60A";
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

	public void clamp() {
		scale = Math.max(0.1f, Math.min(1.5f, scale));
		height = Math.max(-5.0f, Math.min(5.0f, height));
		spacing = Math.max(0.0f, Math.min(1.5f, spacing));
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
			if (list.isEmpty()) list.add(0xFF3B30);
			stopsCache = list.stream().mapToInt(Integer::intValue).toArray();
			stopsSource = gradientColors;
		}
		return stopsCache;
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

	/** Mobs forced on/off as comma lists, for the menu. */
	public String mobList(boolean shown) {
		StringBuilder sb = new StringBuilder();
		mobOverrides.forEach((k, v) -> {
			if (v == shown) {
				if (sb.length() > 0) sb.append(", ");
				sb.append(k.startsWith("minecraft:") ? k.substring(10) : k);
			}
		});
		return sb.toString();
	}

	public void setMobList(boolean shown, String list) {
		mobOverrides.values().removeIf(v -> v == shown);
		for (String part : list.split("[,\\s]+")) {
			if (part.isBlank()) continue;
			String id = part.contains(":") ? part : "minecraft:" + part;
			mobOverrides.put(id.toLowerCase(), shown);
		}
	}
}
