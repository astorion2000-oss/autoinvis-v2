package com.autoinvis;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings stored in config/autoinvis.json (edit the file, then restart the game). */
public class Config {
	/** Is auto-drinking on when the game starts. */
	public boolean autoDrinkOnStart = true;
	/** Drink when this many seconds of the effect are left. */
	public int drinkThresholdSeconds = 10;
	/** Show the info widget. */
	public boolean hudEnabled = true;
	public int hudX = 6;
	public int hudY = 6;
	/** Red edges of the screen when the effect is about to end. */
	public boolean warnEnabled = true;
	/** Start warning when this many seconds are left. */
	public int warnSeconds = 30;
	/** Potion length used for AFK time if the potion does not show it. */
	public int fallbackPotionSeconds = 180;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance = new Config();

	public static Config get() {
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("autoinvis.json");
	}

	public static void load() {
		Path p = path();
		if (Files.exists(p)) {
			try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
				Config loaded = GSON.fromJson(r, Config.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (Exception e) {
				// broken file: keep defaults
			}
		}
		instance.sanitize();
		save();
	}

	public static void save() {
		try (Writer w = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
			GSON.toJson(instance, w);
		} catch (IOException e) {
			// not critical
		}
	}

	private void sanitize() {
		drinkThresholdSeconds = clamp(drinkThresholdSeconds, 3, 60);
		warnSeconds = clamp(warnSeconds, 5, 120);
		fallbackPotionSeconds = clamp(fallbackPotionSeconds, 10, 3600);
		hudX = clamp(hudX, 0, 4000);
		hudY = clamp(hudY, 0, 4000);
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}
}
