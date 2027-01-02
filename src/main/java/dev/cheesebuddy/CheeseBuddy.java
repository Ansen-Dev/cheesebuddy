package dev.cheesebuddy;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class CheeseBuddy implements ClientModInitializer {
	static Config config;

	@Override
	public void onInitializeClient() {
		config = Config.load();
		Buddy buddy = new Buddy();
		KeyMapping nextPose = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.cheesebuddy.pose", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (nextPose.consumeClick()) {
				config.pose = config.pose.next();
				config.save();
				if (client.player != null) {
					client.player.sendSystemMessage(Component.literal("Buddy pose: " + config.pose.label));
				}
			}
			buddy.tick(client);
			Sync.tick(client, buddy);
			if (!client.isPaused() && client.level != null) {
				buddy.sounds.tick(buddy);
				for (Buddy other : Sync.others.values()) other.sounds.tick(other);
			}
		});
		Sync.init();
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			MiniMe.newFrame();
			CheeseRenderer.render(context, buddy);
			for (Buddy other : Sync.others.values()) CheeseRenderer.render(context, other);
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			var root = ClientCommands.literal("cheese");
			root.then(action("toggle", () -> config.enabled = !config.enabled));
			root.then(action("next", () -> config.pose = config.pose.next()));
			root.then(action("roam", () -> config.freeRoam = !config.freeRoam));
			root.then(action("face", () -> config.face = !config.face));
			root.then(action("bite", () -> config.bite = !config.bite));
			root.then(action("mode", () -> config.mode = config.mode.next()));
			root.then(action("eyes", () -> config.frontEyes = !config.frontEyes));
			root.then(action("items", () -> config.heldItems = !config.heldItems));
			root.then(action("armour", () -> config.armour = !config.armour));
			root.then(action("tint", () -> config.cheeseTint = !config.cheeseTint));
			root.then(action("sneak", () -> config.copySneak = !config.copySneak));
			root.then(action("tricks", () -> config.miniTricks = !config.miniTricks));
			root.then(action("chibi", () -> config.chibi = !config.chibi));
			root.then(number("headsize", 1f, 2.2f, v -> config.headSize = v));
			root.then(number("bounce", 0f, 2f, v -> config.bounciness = v));
			root.then(number("strength", 0f, 1f, v -> config.cheeseStrength = v));
			root.then(action("idle", () -> config.idleFun = !config.idleFun));
			root.then(action("sync", () -> config.sync = !config.sync));
			root.then(action("sounds", () -> config.sounds = !config.sounds));
			root.then(action("neo", () -> Activity.request = Activity.Kind.NEO));
			root.then(action("godzilla", () -> config.godzilla = !config.godzilla));
			root.then(action("clear", buddy.activity::wipe));
			root.then(action("build", () -> Activity.request = Activity.Kind.HOUSE)
					.then(action("amazon", () -> Activity.request = Activity.Kind.AMAZON)));
			root.then(action("parkour", () -> Activity.request = Activity.Kind.PARKOUR));
			root.then(number("idledelay", 5f, 120f, v -> config.idleDelay = v));
			root.then(number("minisize", 0.2f, 10f, v -> config.miniSize = v));
			var poses = ClientCommands.literal("pose");
			for (Pose pose : Pose.values()) {
				poses.then(action(pose.name().toLowerCase(Locale.ROOT), () -> config.pose = pose));
			}
			root.then(poses);
			root.then(number("radius", 2f, 12f, v -> config.roamRadius = v));
			root.then(action("reload", () -> {}).executes(ctx -> {
				config = Config.load();
				ctx.getSource().sendFeedback(Component.literal("Cheese config reloaded"));
				return 1;
			}));
			root.then(number("size", 0.1f, 10f, v -> config.size = v));
			root.then(number("distance", 0f, 8f, v -> config.distance = v));
			root.then(number("side", -5f, 5f, v -> config.side = v));
			root.then(number("height", 0f, 5f, v -> config.height = v));
			root.then(number("speed", 0.05f, 1f, v -> config.speed = v));
			dispatcher.register(root);
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> action(String name, Runnable change) {
		return ClientCommands.literal(name).executes(ctx -> {
			change.run();
			config.save();
			ctx.getSource().sendFeedback(Component.literal("Cheese updated: " + name));
			return 1;
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> number(String name, float min, float max, Consumer<Float> setter) {
		return ClientCommands.literal(name).then(ClientCommands.argument("value", FloatArgumentType.floatArg(min, max)).executes(ctx -> {
			float value = FloatArgumentType.getFloat(ctx, "value");
			setter.accept(value);
			config.save();
			ctx.getSource().sendFeedback(Component.literal("Cheese " + name + " = " + value));
			return 1;
		}));
	}
}
