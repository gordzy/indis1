package com.g.lighthealth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** The four settings the mod has. Saved to config/lighthealth.json. */
public final class LightHealthConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("lighthealth.json");

	/** Master switch. */
	public boolean enabled = true;
	/** Extra height in blocks above the default spot. Negative moves it down. */
	public float height = 0.0f;
	/** 1.0 = normal size, 0.1 = 10% size. */
	public float scale = 1.0f;
	/** Show hearts on invisible players. */
	public boolean showInvisible = false;
	/** Hide the server's scoreboard "below name" line (e.g. server-side health numbers). */
	public boolean hideBelowName = false;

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
			System.err.println("[lighthealth] Could not read config, using defaults: " + e);
		}
		instance.clamp();
		save();
	}

	public static void save() {
		try {
			Files.writeString(FILE, GSON.toJson(instance));
		} catch (Exception e) {
			System.err.println("[lighthealth] Could not save config: " + e);
		}
	}

	public void clamp() {
		scale = Math.max(0.1f, Math.min(1.0f, scale));
		height = Math.max(-5.0f, Math.min(5.0f, height));
	}
}
