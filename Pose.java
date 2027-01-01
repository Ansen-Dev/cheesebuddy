package dev.cheesebuddy;

public enum Pose {
	HOP("Hop"), ROLL("Roll"), FLOAT("Float"), BARREL("Barrel Roll"),
	SPIN("Top Spin"), WOBBLE("Wobble"), FLIP("Backflip"), SLEEP("Nap");

	final String label;

	Pose(String label) {
		this.label = label;
	}

	Pose next() {
		return values()[(ordinal() + 1) % values().length];
	}

	/** Lying flat like a wheel in a cheese shop. */
	boolean flat() {
		return this == BARREL || this == SPIN || this == SLEEP;
	}
}
