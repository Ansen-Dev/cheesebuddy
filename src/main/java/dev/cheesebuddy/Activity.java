package dev.cheesebuddy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Things the buddy does while you are idle. All blocks are pretend: drawn on your screen only. */
class Activity {
	enum Kind { NONE, HOUSE, PARKOUR, NEO, AMAZON }

	/** A pretend block: lowest corner, width, height and vanilla texture name. */
	record Block(Vec3 min, float width, float height, String texture) {}

	static Kind request = Kind.NONE; // set by /cheese build, parkour and neo

	Kind doing = Kind.NONE;
	boolean working, jumping, missed;
	Vec3 face; // what to look at while busy

	private final Random random = new Random();
	private ClientLevel level;

	private final List<Block> house = new ArrayList<>();
	private final List<String> materials = new ArrayList<>(); // one stack each, beside the house
	private Vec3 houseAt; // centre of the floor
	private float unit;
	private int built, building = -1;
	String carrying; // texture of the block in its hands, or null
	private int trip, placing;

	private Vec3 amazonAt; // centre of the warehouse floor
	private float cell;
	private int placed, load;

	private final List<Block> course = new ArrayList<>();
	private final List<Vec3> tops = new ArrayList<>();
	private final List<Vec3> bulges = new ArrayList<>(); // sideways swing of the jump onto each top
	private boolean wantNeo;
	private int turned; // quarter turns, so courses fit more places
	private Vec3 courseAt, from, to;
	private Vec3 bulge = Vec3.ZERO;
	private int step, clock, length, pause, linger, style = -1;
	private boolean preferParkour;
	private int rest;

	/** Where the buddy should walk to, or null to follow or wander as normal. */
	Vec3 update(Mover mover, Vec3 owner, Vec3 pos, int idle) {
		if (level != mover.level()) {
			level = mover.level();
			clear();
		}
		// Walk too far away and the builds are forgotten.
		if (houseAt != null && flat(owner, houseAt) > 32) dropHouse();
		if (courseAt != null && flat(owner, courseAt) > 16) dropCourse();
		if (linger > 0 && --linger == 0) dropCourse();
		if (amazonAt != null && flat(owner, amazonAt) > 48) dropAmazon();
		if (rest > 0) rest--;
		working = false;

		Config c = CheeseBuddy.config;
		Kind asked = request;
		request = Kind.NONE;
		if (asked == Kind.AMAZON) {
			stop();
			if (amazonAt == null || placed >= Warehouse.get().size || edge(owner) > 10) planAmazon(mover, owner);
			doing = Kind.AMAZON;
		} else if (asked != Kind.NONE) {
			stop();
			rest = 0;
			// A finished house, or one you have left behind, makes way for a new one here.
			if (asked == Kind.HOUSE && houseAt != null && (built >= house.size() || flat(owner, houseAt) > 10)) dropHouse();
			trip = 0;
			if (asked != Kind.HOUSE) dropCourse();
			wantNeo = asked == Kind.NEO;
			begin(asked == Kind.NEO ? Kind.PARKOUR : asked, mover, owner);
			wantNeo = false;
			if (doing == Kind.NONE) say("Buddy couldn't find a big enough open space here.");
		} else if (doing == Kind.NONE && c.idleFun && rest == 0 && idle > c.idleDelay * 20) {
			boolean unfinished = houseAt == null || built < house.size();
			begin(unfinished && !preferParkour ? Kind.HOUSE : Kind.PARKOUR, mover, owner);
		}
		if (doing == Kind.NONE) return null;

		if (doing == Kind.AMAZON) {
			if (amazonAt == null || edge(owner) > 14) {
				stop();
				return null;
			}
			return buildAmazon(pos);
		}

		Vec3 site = doing == Kind.HOUSE ? houseAt : courseAt;
		if (site == null || flat(owner, site) > 14) {
			stop(); // pause and come after you, progress is kept
			return null;
		}
		return doing == Kind.HOUSE ? build(pos) : parkour(pos);
	}

	/** The buddy's position while it is mid parkour, otherwise null. */
	Vec3 jumpPosition() {
		if (!jumping) return null;
		if (pause > 0) {
			pause--;
			return from;
		}
		float u = Math.min(1, ++clock / (float) length);
		// A miss drifts down gently. A good jump follows an arc.
		double arc = missed ? 0 : 4 * u * (1 - u) * Math.max(0.6, Math.abs(to.y - from.y));
		Vec3 at = from.lerp(to, u).add(0, arc, 0).add(bulge.scale(Math.sin(Math.PI * u)));
		if (u >= 1) land();
		return at;
	}

	/** The warehouse to draw, if there is one. */
	Warehouse.Site site() {
		return amazonAt == null ? null : new Warehouse.Site(amazonAt, cell, placed);
	}

	List<Block> blocks() {
		List<Block> all = new ArrayList<>(house.subList(0, Math.min(built, house.size())));
		all.addAll(course);
		if (amazonAt != null && placed < Warehouse.get().size) { // its supply stack, by one corner
			float big = unitFor();
			Vec3 at = amazonAt.add(halfX() + 0.6, 0, halfZ());
			for (int i = 0; i < 2; i++) {
				all.add(new Block(at.add(-big / 2, i * big, -big / 2), big, big, Warehouse.get().texture(placed)));
			}
		}
		// A stack for every kind of block still needed, gone once that kind is used up.
		for (int i = 0; i < materials.size(); i++) {
			String material = materials.get(i);
			int left = 0;
			for (int j = built; j < house.size(); j++) if (house.get(j).texture().equals(material)) left++;
			for (int level = 0; level < Math.min(2, left); level++) {
				all.add(new Block(stack(i).add(-unit / 2, level * unit, -unit / 2), unit, unit, material));
			}
		}
		return all;
	}

	void stop() {
		doing = Kind.NONE;
		jumping = working = missed = false;
		face = null;
		carrying = null;
		placing = 0;
	}

	/** For /cheese clear: remove everything and wait a while before starting again. */
	void wipe() {
		clear();
		request = Kind.NONE;
		rest = 600;
	}

	void clear() {
		stop();
		dropHouse();
		dropCourse();
		dropAmazon();
	}

	private void dropAmazon() {
		if (doing == Kind.AMAZON) stop();
		amazonAt = null;
		placed = 0;
	}

	private float unitFor() {
		return Math.clamp(cell * 4, 0.25f, 0.6f);
	}

	// Half the model's footprint, plus the path round it.
	private double halfX() {
		return Warehouse.get().wide * cell / 2 + 0.8;
	}

	private double halfZ() {
		return Warehouse.get().deep * cell / 2 + 0.8;
	}

	/** How far you are from the edge of the warehouse. */
	private double edge(Vec3 owner) {
		return Math.hypot(Math.max(0, Math.abs(owner.x - amazonAt.x) - halfX()),
				Math.max(0, Math.abs(owner.z - amazonAt.z) - halfZ()));
	}

	/** Puts it on the ground in front of you, far enough that you are not inside it. */
	private void planAmazon(Mover mover, Vec3 owner) {
		cell = (float) Math.clamp(mover.tall() * 0.1, 0.08, 0.25);
		placed = 0;
		load = 0;
		trip = 0;
		var player = Minecraft.getInstance().player;
		double facing = Math.toRadians(player == null ? 0 : player.getYRot());
		double fx = -Math.sin(facing), fz = Math.cos(facing);
		double reach = Math.abs(fx) > Math.abs(fz) ? halfX() / Math.abs(fx) : halfZ() / Math.abs(fz);
		amazonAt = new Vec3(owner.x + fx * (reach + 2), Math.floor(owner.y + 0.01), owner.z + fz * (reach + 2));
	}

	/** Distance along the path round the warehouse of the point nearest to (x, z), measured from its centre. */
	private double along(double x, double z) {
		double a = halfX(), b = halfZ();
		x = Math.clamp(x, -a, a);
		z = Math.clamp(z, -b, b);
		double north = z + b, east = a - x, south = b - z, west = x + a;
		double nearest = Math.min(Math.min(north, east), Math.min(south, west));
		if (nearest == north) return x + a;
		if (nearest == east) return 2 * a + z + b;
		if (nearest == south) return 2 * a + 2 * b + a - x;
		return 4 * a + 2 * b + b - z;
	}

	private Vec3 onPath(double t) {
		double a = halfX(), b = halfZ(), round = 4 * a + 4 * b;
		t = (t % round + round) % round;
		if (t < 2 * a) return amazonAt.add(t - a, 0, -b);
		if (t < 2 * a + 2 * b) return amazonAt.add(a, 0, t - 2 * a - b);
		if (t < 4 * a + 2 * b) return amazonAt.add(a - (t - 2 * a - 2 * b), 0, b);
		return amazonAt.add(-a, 0, b - (t - 4 * a - 2 * b));
	}

	/** Same routine as a house, but each trip places a whole load of cubes. */
	private Vec3 buildAmazon(Vec3 pos) {
		Warehouse model = Warehouse.get();
		if (placed >= model.size) {
			stop();
			rest = 100;
			return null;
		}
		double goalAt;
		if (carrying == null) {
			goalAt = along(halfX(), halfZ());
		} else {
			Vec3 spot = model.offset(Math.min(placed, model.size - 1)).scale(cell);
			goalAt = along(spot.x, spot.z);
		}
		Vec3 goal = onPath(goalAt);
		face = amazonAt;
		if (flat(pos, goal) < 0.8 || ++trip > 600) {
			if (carrying == null) {
				carrying = model.texture(placed);
				trip = 0;
			} else {
				working = true;
				placed = Math.min(model.size, placed + 25);
				trip = 0;
				if (++load >= 24 || placed >= model.size) {
					load = 0;
					carrying = null;
				}
			}
			return goal;
		}
		// Follow the path round, whichever way is shorter.
		double round = 4 * halfX() + 4 * halfZ();
		double from = along(pos.x - amazonAt.x, pos.z - amazonAt.z);
		double turn = Math.IEEEremainder(goalAt - from, round);
		return Math.abs(turn) < 1.5 ? goal : onPath(from + Math.copySign(1.5, turn));
	}

	private void dropHouse() {
		if (doing == Kind.HOUSE) stop();
		house.clear();
		materials.clear();
		houseAt = null;
		built = 0;
	}

	private void dropCourse() {
		if (doing == Kind.PARKOUR) stop();
		course.clear();
		tops.clear();
		bulges.clear();
		courseAt = null;
		linger = 0;
	}

	private static void say(String text) {
		var player = Minecraft.getInstance().player;
		if (player != null) player.sendSystemMessage(Component.literal(text));
	}

	private static double flat(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
	}

	private void begin(Kind kind, Mover mover, Vec3 owner) {
		if (kind == Kind.HOUSE && (houseAt != null || planHouse(mover, owner))) doing = Kind.HOUSE;
		else if (planCourse(mover, owner)) doing = Kind.PARKOUR;
		else rest = 200; // no room here, try again shortly
		preferParkour = doing == Kind.HOUSE;
	}

	/** A flat, empty spot near you with ground under all four corners. */
	private Vec3 spot(Mover mover, Vec3 owner, double half, double tall) {
		for (double reach = 3; reach <= 7; reach += 1.5) {
			double start = random.nextDouble() * Math.PI * 2;
			for (int i = 0; i < 8; i++) {
				double x = owner.x + Math.cos(start + i * Math.PI / 4) * reach;
				double z = owner.z + Math.sin(start + i * Math.PI / 4) * reach;
				for (int dy = 1; dy >= -3; dy--) {
					double y = Math.floor(owner.y + 0.01) + dy;
					if (!mover.level().noCollision(new AABB(x - half, y + 0.01, z - half, x + half, y + tall, z + half))) continue;
					boolean held = true;
					for (int corner = 0; corner < 4; corner++) {
						double cx = x + (corner % 2 == 0 ? -half : half), cz = z + (corner < 2 ? -half : half);
						held &= !mover.level().noCollision(new AABB(cx - 0.05, y - 0.2, cz - 0.05, cx + 0.05, y - 0.01, cz + 0.05));
					}
					if (held) return new Vec3(x, y, z);
				}
			}
		}
		return null;
	}

	private boolean planHouse(Mover mover, Vec3 owner) {
		unit = (float) Math.clamp(mover.tall() * 0.5, 0.25, 1.0);
		houseAt = spot(mover, owner, unit * 4, unit * 9);
		if (houseAt == null) return false;
		built = 0;
		house.clear();
		materials.clear();
		// A different building from last time.
		building = building < 0 ? random.nextInt(4) : (building + 1 + random.nextInt(3)) % 4;
		switch (building) {
			case 0 -> cottage();
			case 1 -> tower();
			case 2 -> well();
			default -> igloo();
		}
		for (Block block : house) if (!materials.contains(block.texture())) materials.add(block.texture());
		trip = 0;
		return true;
	}

	/** One square layer: the whole floor, or just the wall around it. */
	private void layer(int y, int r, boolean hollow, String texture) {
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				if (!hollow || Math.abs(x) == r || Math.abs(z) == r) part(x, y, z, texture);
			}
		}
	}

	private void cottage() {
		layer(0, 2, false, "cobblestone");
		for (int y = 1; y < 4; y++) {
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					if (Math.abs(x) != 2 && Math.abs(z) != 2 || x == 0 && z == 2 && y < 3) continue; // inside, or doorway
					if (Math.abs(x) == 2 && Math.abs(z) == 2) part(x, y, z, "oak_log");
					else part(x, y, z, y == 2 && (x == 0 || z == 0) ? "glass" : "oak_planks");
				}
			}
		}
		for (int i = 0; i < 3; i++) layer(4 + i, 2 - i, false, "spruce_planks");
	}

	private void tower() {
		layer(0, 1, false, "cobblestone");
		for (int y = 1; y < 6; y++) layer(y, 1, true, y == 4 ? "glass" : "stone_bricks");
		layer(6, 2, false, "spruce_planks");
		for (int x = -2; x <= 2; x += 2) {
			for (int z = -2; z <= 2; z += 2) if (x != 0 || z != 0) part(x, 7, z, "stone_bricks");
		}
	}

	private void well() {
		layer(0, 1, false, "mossy_cobblestone");
		layer(1, 1, true, "cobblestone");
		for (int y = 2; y < 4; y++) {
			for (int x = -1; x <= 1; x += 2) {
				for (int z = -1; z <= 1; z += 2) part(x, y, z, "oak_log");
			}
		}
		layer(4, 1, false, "oak_planks");
		part(0, 5, 0, "oak_planks");
	}

	private void igloo() {
		layer(0, 2, false, "snow");
		for (int y = 1; y < 3; y++) {
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					boolean wall = (Math.abs(x) == 2 || Math.abs(z) == 2) && !(Math.abs(x) == 2 && Math.abs(z) == 2);
					if (wall && !(x == 0 && z == 2)) part(x, y, z, y == 2 && x == 0 ? "ice" : "snow");
				}
			}
		}
		layer(3, 1, false, "snow");
	}

	private void part(int x, int y, int z, String texture) {
		house.add(new Block(houseAt.add((x - 0.5) * unit, y * unit, (z - 0.5) * unit), unit, unit, texture));
	}

	/** Where the stack of one material stands, just outside the path round the house. */
	private Vec3 stack(int i) {
		return houseAt.add(unit * 4.4, 0, unit * (2 - i * 1.4));
	}

	/** Fetch a block from its stack, carry it round to the right side, place it, repeat. */
	private Vec3 build(Vec3 pos) {
		if (built >= house.size()) {
			stop();
			rest = 100;
			return null;
		}
		double ring = unit * 3.4;
		Vec3 goal;
		if (carrying == null) {
			// Stand next to the stack of the block it needs.
			goal = stack(materials.indexOf(house.get(built).texture())).add(ring - unit * 4.4, 0, 0);
		} else {
			Vec3 spot = house.get(built).min().add(unit / 2, 0, unit / 2).subtract(houseAt);
			double far = Math.max(Math.abs(spot.x), Math.abs(spot.z));
			goal = far < 0.01 ? houseAt.add(0, 0, ring) : houseAt.add(spot.x / far * ring, 0, spot.z / far * ring);
		}
		face = houseAt;
		trip++;
		// Give up on walking if something is in the way for too long.
		if (flat(pos, goal) < Math.max(0.5, unit) || trip > 160) {
			if (carrying == null) {
				carrying = house.get(built).texture();
				trip = 0;
			} else {
				working = true;
				if (++placing % 6 == 0) {
					built++;
					// Puts down up to three of the same block per trip.
					if (placing >= 18 || built >= house.size() || !house.get(built).texture().equals(carrying)) {
						carrying = null;
						placing = 0;
						trip = 0;
					}
				}
			}
			return goal;
		}
		// Walk round the outside of the building, not through it.
		double now = Math.atan2(pos.z - houseAt.z, pos.x - houseAt.x);
		double turn = Math.IEEEremainder(Math.atan2(goal.z - houseAt.z, goal.x - houseAt.x) - now, Math.PI * 2);
		if (Math.abs(turn) < 0.8) return goal;
		double next = now + Math.copySign(0.8, turn);
		double reach = ring / Math.max(Math.abs(Math.cos(next)), Math.abs(Math.sin(next)));
		return houseAt.add(Math.cos(next) * reach, 0, Math.sin(next) * reach);
	}

	/** Turns an offset by the course's quarter turns. */
	private Vec3 turn(double x, double y, double z) {
		return switch (turned) {
			case 1 -> new Vec3(-z, y, x);
			case 2 -> new Vec3(-x, y, -z);
			case 3 -> new Vec3(z, y, -x);
			default -> new Vec3(x, y, z);
		};
	}

	private void pad(double x, double y, double z, double swing, float wide, String texture) {
		Vec3 top = courseAt.add(turn(x, y, z));
		tops.add(top);
		bulges.add(turn(0, 0, swing));
		course.add(new Block(top.add(-wide / 2, -0.2, -wide / 2), wide, 0.2f, texture));
	}

	private boolean planCourse(Mover mover, Vec3 owner) {
		dropCourse();
		trip = 0;
		// 0 spiral, 1 staircase, 2 neos ending in a triple, 3 long jumps
		if (wantNeo) style = 2;
		else style = style < 0 ? random.nextInt(4) : (style + 1 + random.nextInt(3)) % 4;
		double u = Math.clamp(mover.tall(), 0.5, 2.0);
		float wide = (float) Math.clamp(mover.half() * 2.2, 0.4, 1.5);
		// Try a few spots, facing each way, until everything fits.
		for (int attempt = 0; attempt < 6; attempt++) {
			Vec3 found = spot(mover, owner, 0.4, 1);
			if (found == null) return false;
			for (turned = 0; turned < 4; turned++) {
				courseAt = found;
				layOut(u, wide);
				boolean fits = true;
				for (int i = 0; i < tops.size(); i++) {
					Vec3 top = tops.get(i);
					fits &= mover.free(top.x, top.y, top.z);
					if (i > 0 && bulges.get(i).lengthSqr() > 0) {
						Vec3 mid = tops.get(i - 1).lerp(top, 0.5).add(bulges.get(i));
						fits &= mover.free(mid.x, mid.y, mid.z);
					}
				}
				if (fits) {
					step = 0;
					return true;
				}
				dropCourse();
			}
		}
		return false;
	}

	private void layOut(double u, float wide) {
		if (style == 0) {
			double[] heights = {0.3, 0.7, 1.1, 1.5, 1.1, 1.6, 0.9, 0.4};
			for (int i = 0; i < heights.length; i++) {
				pad(Math.cos(i * Math.PI / 4) * 2 * u, heights[i] * u, Math.sin(i * Math.PI / 4) * 2 * u,
						0, wide, i % 2 == 0 ? "emerald_block" : "gold_block");
			}
		} else if (style == 1) {
			for (int i = 0; i < 7; i++) pad((i - 3) * 1.2 * u, (0.4 + i * 0.4) * u, 0, 0, wide, "bricks");
		} else if (style == 2) {
			float block = (float) (0.6 * u);
			double x = -(9 * block + 3 * wide / 2) / 2; // centred on the spot
			pad(x, u, 0, 0, wide, "diamond_block");
			for (int gap = 1; gap <= 3; gap++) {
				double next = x + (gap + 1) * block + wide / 2;
				// The wall it has to swing around: one, two, then three blocks wide.
				for (int i = 0; i < gap; i++) {
					double wx = (x + next) / 2 + (i - (gap - 1) / 2.0) * block;
					for (int y = 0; y < 5; y++) {
						Vec3 centre = courseAt.add(turn(wx, y * block, 0));
						course.add(new Block(centre.add(-block / 2, 0, -block / 2), block, block,
								gap == 3 ? "obsidian" : "stone_bricks"));
					}
				}
				x = next;
				pad(x, u, 0, 1.3 * u + wide / 2, wide, gap == 3 ? "emerald_block" : "diamond_block");
			}
		} else {
			double x = -5 * u;
			for (int i = 0; i < 5; i++) {
				pad(x, 0.8 * u, 0, 0, wide, "quartz_block_side");
				x += (1.5 + i * 0.35) * u;
			}
		}
	}

	private Vec3 parkour(Vec3 pos) {
		Vec3 first = tops.get(0);
		Vec3 start = new Vec3(first.x, courseAt.y, first.z);
		if (jumping) return start;
		// Start from where it is if it can't reach the start within 10 seconds.
		if (flat(pos, start) < 0.8 && Math.abs(pos.y - start.y) < 1.2 || ++trip > 200) {
			step = 0;
			trip = 0;
			jumping = true;
			jump(pos, first, 12, Vec3.ZERO);
		}
		return start;
	}

	private void jump(Vec3 a, Vec3 b, int ticks, Vec3 swing) {
		from = a;
		to = b;
		bulge = swing;
		clock = 0;
		length = ticks;
		pause = 4;
	}

	private void land() {
		if (missed) {
			missed = false; // floated down, now have another go at the same block
			jump(to, tops.get(step), 16, Vec3.ZERO);
			return;
		}
		if (step >= tops.size()) { // back on the ground, course done
			jumping = false;
			linger = 60;
			rest = 100;
			doing = Kind.NONE;
			face = null;
			return;
		}
		Vec3 here = to;
		step++;
		if (step >= tops.size()) {
			jump(here, new Vec3(here.x, courseAt.y, here.z), 12, Vec3.ZERO);
			return;
		}
		Vec3 next = tops.get(step);
		Vec3 swing = bulges.get(step);
		// The triple neo is hard, so it misses that one more often.
		if (random.nextInt(style == 2 && step == 3 ? 3 : 9) == 0) {
			missed = true;
			jump(here, new Vec3((here.x + next.x) / 2 + swing.x, courseAt.y, (here.z + next.z) / 2 + swing.z), 35, Vec3.ZERO);
		} else {
			jump(here, next, swing.lengthSqr() > 0 ? 16 : 12, swing);
		}
	}
}
