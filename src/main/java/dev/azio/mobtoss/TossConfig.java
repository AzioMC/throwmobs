package dev.azio.mobtoss;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Settings, saved to config/mobtoss.json. */
public class TossConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static TossConfig instance = new TossConfig();

	/** you grab the nearest mob or player inside this radius, in blocks */
	public double reach = 3.0;
	/** how far in front of your eyes the grabbed creature is held */
	public double holdDistance = 1.8;
	/** throw speed (blocks per tick) at the lowest and the highest bar value */
	public double minPower = 0.6;
	public double maxPower = 2.6;
	/** ticks for the power bar to go up and down once while you hold right click */
	public int barCycleTicks = 40;
	/** power used when you throw without ever having charged (0 to 1) */
	public double defaultPower = 0.4;
	/** ticks you must wait between two actions */
	public int cooldownTicks = 8;
	/** biggest width or height (in blocks) of something you can grab */
	public double maxSize = 4.0;
	public boolean allowPlayers = true;
	/** entity ids that can never be grabbed */
	public List<String> blockedEntities = new ArrayList<>(List.of("minecraft:ender_dragon", "minecraft:wither"));
	/** thrown creatures hurt what they land on and what they crash into */
	public boolean impactDamage = true;
	public boolean collisions = true;
	public double damageMultiplier = 1.5;
	public double damageCap = 8.0;

	public static TossConfig get() {
		return instance;
	}

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("mobtoss.json");
		try {
			if (Files.exists(path)) {
				TossConfig loaded = GSON.fromJson(Files.readString(path), TossConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			}
			Files.writeString(path, GSON.toJson(instance));
		} catch (IOException | RuntimeException e) {
			MobTossMod.LOGGER.warn("Could not read/write mobtoss.json, using defaults", e);
		}
	}
}
