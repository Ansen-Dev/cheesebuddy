package dev.cheesebuddy;

public enum Mode {
	WHEEL("Cheese Wheel"), MINI_ME("Mini Me");

	final String label;

	Mode(String label) {
		this.label = label;
	}

	Mode next() {
		return values()[(ordinal() + 1) % values().length];
	}
}
