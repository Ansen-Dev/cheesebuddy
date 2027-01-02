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
	public Pose pose = Pose.HOP;
	public Mode mode = Mode.WHEEL;
	public boolean frontEyes = false;  // wheel: eyes on the rind instead of the flat side
	public float miniSize = 0.5f;      // mini me: fraction of your own size
	public boolean chibi = true;       // big head, tiny body
	public float headSize = 1.7f;      // chibi head scale
	public boolean heldItems = true;
	public boolean armour = true;
	public boolean cheeseTint = true;  // tint the mini me skin to match the cheese
	public float cheeseStrength = 0.8f; // how much cheese colour goes over your skin
	public float bounciness = 1f;       // 0 turns the extra bouncing off
	public boolean idleFun = false;     // build and parkour while you stand still
	public float idleDelay = 30;        // seconds of standing still first
	public boolean sync = true;         // share buddies on servers that have the plugin
	public boolean sounds = true;
	public boolean godzilla = false;
	public boolean copySneak = true;
	public boolean miniTricks = false; // mini me does the wheel's pose animations
	public boolean freeRoam = false;
	public float roamRadius = 5f;
	public float size = 0.6f;     // diameter in blocks
	public float distance = 1.5f; // blocks behind you
	public float side = 1.0f;     // positive = right, negative = left
	public float height = 1.4f;   // float mode only
	public float speed = 0.25f;   // 0.05 lazy, 1 instant
	public boolean face = true;
	public boolean bite = false;  // nibble out of the edge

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

	Config clean() {
		if (type == null) type = CheeseType.CHEDDAR;
		if (pose == null) pose = Pose.HOP;
		if (mode == null) mode = Mode.WHEEL;
		miniSize = Math.clamp(miniSize, 0.2f, 10f);
		idleDelay = Math.clamp(idleDelay, 5f, 120f);
		headSize = Math.clamp(headSize, 1f, 2.2f);
		cheeseStrength = Math.clamp(cheeseStrength, 0f, 1f);
		bounciness = Math.clamp(bounciness, 0f, 2f);
		roamRadius = Math.clamp(roamRadius, 2f, 12f);
		size = Math.clamp(size, 0.1f, 10f);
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
