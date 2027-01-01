package dev.cheesebuddy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("cheesebuddy.json");

	public boolean enabled = true;
	public CheeseType type = CheeseType.CHEDDAR;
	public String mode = "roll"; // "roll" or "float"
	public float size = 0.6f;     // diameter in blocks
	public float distance = 1.5f; // blocks behind you
	public float side = 1.0f;     // positive = right, negative = left
	public float height = 1.4f;   // float mode only
	public float speed = 0.25f;   // 0.05 lazy, 1 instant
	public boolean eyes = true;
	public boolean wedge = true;  // slice missing

	static Config load() {
		try {
			if (Files.exists(PATH)) {
				Config c = GSON.fromJson(Files.readString(PATH), Config.class);
				if (c != null) return c.clean();
			}
		} catch (IOException | RuntimeException e) {
			System.err.println("[cheesebuddy] Could not read config: " + e);
			return new Config(); // leave the broken file alone so it can be fixed
		}
		Config c = new Config();
		c.save();
		return c;
	}

	private Config clean() {
		if (type == null) type = CheeseType.CHEDDAR;
		if (!"float".equals(mode)) mode = "roll";
		size = Math.clamp(size, 0.1f, 3f);
		distance = Math.clamp(distance, 0f, 8f);
		side = Math.clamp(side, -5f, 5f);
		height = Math.clamp(height, 0f, 5f);
		speed = Math.clamp(speed, 0.05f, 1f);
		return this;
	}

	void save() {
		try {
			Files.writeString(PATH, GSON.toJson(this));
		} catch (IOException e) {
			System.err.println("[cheesebuddy] Could not save config: " + e);
		}
	}
}
