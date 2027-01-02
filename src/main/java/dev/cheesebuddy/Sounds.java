package dev.cheesebuddy;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Works out what a buddy just did from how it changed, so synced buddies make noise too. */
class Sounds {
	private boolean falling, swimming, carrying, rising;
	private double lastY;
	private boolean zilla;

	void tick(Buddy b) {
		if (b.pos == null || b.look == null || !b.look.enabled) return;
		double dy = b.pos.y - lastY;
		boolean up = dy > 0.02, down = dy < -0.02;

		if (b.swimming && !swimming) play(b, "entity.player.splash", 0.4f, 1.4f);
		if (b.falling && b.age % 5 == 0) play(b, "entity.bat.takeoff", 0.15f, 1.8f); // propeller
		if (falling && !b.falling && !b.swimming) play(b, "entity.generic.small_fall", 0.7f, 1.2f);
		if (b.carrying != null && !carrying) play(b, "entity.item.pickup", 0.4f, 1.2f);
		if (b.working && b.carrying != null && b.age % 6 == 0) play(b, "block." + material(b.carrying) + ".place", 0.6f, 1.1f);
		// Take-off during parkour.
		if (b.busy && up && !rising && Math.abs(dy) < 2) play(b, "block.wool.step", 0.8f, 1.3f);

		boolean godzilla = b.look.godzilla;
		if (godzilla && !zilla) play(b, "entity.ender_dragon.growl", 0.35f, 1.3f);
		if (!godzilla && zilla) play(b, "block.beacon.deactivate", 0.7f, 1.4f);
		if (b.breathing()) {
			if (b.zilla % 160 == 1) play(b, "entity.ravager.roar", 0.5f, 1.4f);
			if (b.age % 4 == 0) play(b, "item.firecharge.use", 0.35f, 0.8f);
		}
		if (godzilla && b.scales >= 1 && b.moving > 0.2f && b.age % 9 == 0) play(b, "entity.ravager.step", 0.4f, 0.9f);
		zilla = godzilla;

		falling = b.falling;
		swimming = b.swimming;
		carrying = b.carrying != null;
		if (up) rising = true;
		else if (down) rising = false;
		else if (Math.abs(dy) < 0.005) rising = false;
		lastY = b.pos.y;
	}

	private static String material(String texture) {
		if (texture.contains("planks") || texture.contains("log")) return "wood";
		if (texture.equals("glass") || texture.equals("ice")) return "glass";
		if (texture.equals("snow")) return "snow";
		return "stone";
	}

	private static void play(Buddy b, String name, float volume, float pitch) {
		Minecraft client = Minecraft.getInstance();
		if (!CheeseBuddy.config.sounds || client.level == null) return;
		client.level.playLocalSound(b.pos.x, b.pos.y, b.pos.z,
				SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(name)),
				SoundSource.NEUTRAL, volume, pitch, false);
	}
}
