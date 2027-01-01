package dev.cheesebuddy;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.Consumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.network.chat.Component;

public class CheeseBuddy implements ClientModInitializer {
	static Config config;

	@Override
	public void onInitializeClient() {
		config = Config.load();
		Buddy buddy = new Buddy();
		ClientTickEvents.END_CLIENT_TICK.register(buddy::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> CheeseRenderer.render(context, buddy));

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			var root = ClientCommands.literal("cheese");
			root.then(action("toggle", () -> config.enabled = !config.enabled));
			root.then(action("roll", () -> config.mode = "roll"));
			root.then(action("float", () -> config.mode = "float"));
			root.then(action("eyes", () -> config.eyes = !config.eyes));
			root.then(action("wedge", () -> config.wedge = !config.wedge));
			root.then(action("reload", () -> {}).executes(ctx -> {
				config = Config.load();
				ctx.getSource().sendFeedback(Component.literal("Cheese config reloaded"));
				return 1;
			}));
			root.then(number("size", 0.1f, 3f, v -> config.size = v));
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
