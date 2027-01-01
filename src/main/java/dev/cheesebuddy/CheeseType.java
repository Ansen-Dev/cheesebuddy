package dev.cheesebuddy;

public enum CheeseType {
	CHEDDAR("Cheddar", 0xFFFFC04A), SWISS("Swiss", 0xFFFFEC80), GOUDA("Gouda", 0xFFFFA070), BRIE("Brie", 0xFFFFF6DC),
	BLUE("Blue Cheese", 0xFFA8C8F0), PARMESAN("Parmesan", 0xFFE8C488), PEPPER_JACK("Pepper Jack", 0xFFD0F0A0);

	final String label;
	final int tint; // ARGB, multiplied over the mini me skin

	CheeseType(String label, int tint) {
		this.label = label;
		this.tint = tint;
	}
}
