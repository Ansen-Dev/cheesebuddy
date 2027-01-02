package dev.cheesebuddy;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

class ConfigScreen extends Screen {
	private final Screen parent;
	private int slot;

	ConfigScreen(Screen parent) {
		super(Component.literal("Cheese Buddy Settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		slot = 0;
		Config c = CheeseBuddy.config;

		StringWidget heading = new StringWidget(title, font);
		heading.setPosition((width - heading.getWidth()) / 2, 12);
		addRenderableWidget(heading);

		boolean mini = c.mode == Mode.MINI_ME;
		toggle(() -> "Buddy: " + onOff(c.enabled), () -> c.enabled = !c.enabled);
		toggle(() -> "Mode: " + c.mode.label, () -> {
			c.mode = c.mode.next();
			rebuildWidgets();
		});
		toggle(() -> "Cheese: " + c.type.label, () -> {
			CheeseType[] all = CheeseType.values();
			c.type = all[(c.type.ordinal() + 1) % all.length];
		});
		toggle(() -> "Pose: " + c.pose.label, () -> c.pose = c.pose.next());
		if (mini) {
			toggle(() -> "Chibi: " + onOff(c.chibi), () -> c.chibi = !c.chibi);
			toggle(() -> "Held items: " + onOff(c.heldItems), () -> c.heldItems = !c.heldItems);
			toggle(() -> "Armour: " + onOff(c.armour), () -> c.armour = !c.armour);
			toggle(() -> "Cheese skin: " + onOff(c.cheeseTint), () -> c.cheeseTint = !c.cheeseTint);
			toggle(() -> "Copy sneaking: " + onOff(c.copySneak), () -> c.copySneak = !c.copySneak);
			toggle(() -> "Pose tricks: " + onOff(c.miniTricks), () -> c.miniTricks = !c.miniTricks);
		} else {
			toggle(() -> "Eyes: " + (c.frontEyes ? "Front" : "Side"), () -> c.frontEyes = !c.frontEyes);
			toggle(() -> "Face: " + onOff(c.face), () -> c.face = !c.face);
			toggle(() -> "Bite mark: " + onOff(c.bite), () -> c.bite = !c.bite);
		}
		toggle(() -> "Free roam: " + onOff(c.freeRoam), () -> c.freeRoam = !c.freeRoam);
		toggle(() -> "Multiplayer: " + onOff(c.sync), () -> c.sync = !c.sync);
		toggle(() -> "Sounds: " + onOff(c.sounds), () -> c.sounds = !c.sounds);
		toggle(() -> "Godzilla: " + onOff(c.godzilla), () -> c.godzilla = !c.godzilla);
		toggle(() -> "Idle fun: " + onOff(c.idleFun), () -> c.idleFun = !c.idleFun);
		slider("Idle delay (s)", 5f, 120f, c.idleDelay, v -> c.idleDelay = v);
		if (mini) {
			slider("Mini me size", 0.2f, 10f, c.miniSize, v -> c.miniSize = v);
			slider("Head size", 1f, 2.2f, c.headSize, v -> c.headSize = v);
			slider("Colour strength", 0f, 1f, c.cheeseStrength, v -> c.cheeseStrength = v);
		} else slider("Size", 0.1f, 10f, c.size, v -> c.size = v);
		slider("Bounciness", 0f, 2f, c.bounciness, v -> c.bounciness = v);
		slider("Distance", 0f, 8f, c.distance, v -> c.distance = v);
		slider("Left / Right", -5f, 5f, c.side, v -> c.side = v);
		slider("Float height", 0f, 5f, c.height, v -> c.height = v);
		slider("Follow speed", 0.05f, 1f, c.speed, v -> c.speed = v);
		slider("Roam radius", 2f, 12f, c.roamRadius, v -> c.roamRadius = v);

		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
				.bounds(width / 2 - 75, 30 + (slot + 2) / 3 * 22 + 2, 150, 20).build());
	}

	private static String onOff(boolean value) {
		return value ? "ON" : "OFF";
	}

	private int nextX() {
		return width / 2 - 184 + (slot % 3) * 124;
	}

	private int nextY() {
		return 30 + (slot / 3) * 22;
	}

	private void toggle(Supplier<String> label, Runnable change) {
		addRenderableWidget(Button.builder(Component.literal(label.get()), button -> {
			change.run();
			button.setMessage(Component.literal(label.get()));
		}).bounds(nextX(), nextY(), 120, 20).build());
		slot++;
	}

	private void slider(String name, float min, float max, float current, Consumer<Float> setter) {
		addRenderableWidget(new AbstractSliderButton(nextX(), nextY(), 120, 20, Component.empty(), (current - min) / (max - min)) {
			{
				updateMessage();
			}

			private float amount() {
				return Math.round((min + (float) value * (max - min)) * 20) / 20f;
			}

			@Override
			protected void updateMessage() {
				setMessage(Component.literal(name + ": " + String.format("%.2f", amount())));
			}

			@Override
			protected void applyValue() {
				setter.accept(amount());
			}
		});
		slot++;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		CheeseBuddy.config.save();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
