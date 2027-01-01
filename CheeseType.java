package dev.cheesebuddy;

public enum CheeseType {
	CHEDDAR("Cheddar"), SWISS("Swiss"), GOUDA("Gouda"), BRIE("Brie"),
	BLUE("Blue Cheese"), PARMESAN("Parmesan"), PEPPER_JACK("Pepper Jack");

	final String label;

	CheeseType(String label) {
		this.label = label;
	}
}
