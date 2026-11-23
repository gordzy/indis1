package com.g.lighthealth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** All settings for Light Health Indicators. Saved to config/lighthealth.json. */
public final class LightHealthConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("lighthealth.json");

	/** Master switch. */
	public boolean enabled = true;
	/** Extra height in blocks on top of the automatic position. Negative moves it down. */
	public float height = 0.0f;
	/** 1.0 = normal size, 0.1 = 10% size. */
	public float scale = 1.0f;
	/** Gap between hearts. 1.0 = normal, 0 = stacked on each other, 2 = double. */
	public float spacing = 1.0f;
	/** Show hearts on invisible entities that are glowing or wearing armour. Fully invisible ones never show. */
	public boolean showInvisible = false;
	/** Hide the server's scoreboard "below name" line. */
	public boolean hideBelowName = false;
	/** Default for all mobs. */
	public boolean showMobs = true;
	/** Per-mob overrides, e.g. "minecraft:zombie" -> false. Missing = use showMobs. */
	public Map<String, Boolean> mobOverrides = new HashMap<>();

	private static LightHealthConfig instance = new LightHealthConfig();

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
			System.err.println("[Light Health Indicators] Could not read config, using defaults: " + e);
		}
		if (instance.mobOverrides == null) instance.mobOverrides = new HashMap<>();
		instance.clamp();
		save();
	}

	public static void save() {
		try {
			instance.clamp();
			Files.writeString(FILE, GSON.toJson(instance));
		} catch (Exception e) {
			System.err.println("[Light Health Indicators] Could not save config: " + e);
		}
	}

	public void clamp() {
		scale = Math.max(0.1f, Math.min(1.0f, scale));
		height = Math.max(-5.0f, Math.min(5.0f, height));
		spacing = Math.max(0.0f, Math.min(2.0f, spacing));
	}

	public boolean isMobShown(String id) {
		Boolean o = mobOverrides.get(id);
		return o != null ? o : showMobs;
	}
}
