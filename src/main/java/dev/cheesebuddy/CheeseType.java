package dev.cheesebuddy;

public enum CheeseType {
	CHEDDAR("Cheddar", 0xFFFFC04A, 0), SWISS("Swiss", 0xFFFFEC80, 0xFFC8A030), GOUDA("Gouda", 0xFFFFA070, 0), BRIE("Brie", 0xFFFFF6DC, 0),
	BLUE("Blue Cheese", 0xFFA8C8F0, 0xFF3D6E90), PARMESAN("Parmesan", 0xFFE8C488, 0), PEPPER_JACK("Pepper Jack", 0xFFD0F0A0, 0xFFC83020);

	final String label;
	final int tint;  // ARGB, main colour of the mini me skin
	final int speck; // ARGB of flecks on the skin, 0 for none

	CheeseType(String label, int tint, int speck) {
		this.label = label;
		this.tint = tint;
		this.speck = speck;
	}
}
