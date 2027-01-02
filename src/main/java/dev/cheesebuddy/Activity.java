package dev.cheesebuddy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Things the buddy does while you are idle. All blocks are pretend: drawn on your screen only. */
class Activity {
	enum Kind { NONE, HOUSE, PARKOUR }

	/** A pretend block: lowest corner, width, height and vanilla texture name. */
	record Block(Vec3 min, float width, float height, String texture) {}

	static Kind request = Kind.NONE; // set by /cheese build and /cheese parkour

	Kind doing = Kind.NONE;
	boolean working, jumping, missed;
	Vec3 face; // what to look at while busy

	private final Random random = new Random();
	private ClientLevel level;

	private final List<Block> house = new ArrayList<>();
	private final List<Block> pile = new ArrayList<>();
	private Vec3 houseAt; // centre of the floor
	private float unit;
	private int built, building = -1;
	String carrying; // texture of the block in its hands, or null
	private int trip, placing;

	private final List<Block> course = new ArrayList<>();
	private final List<Vec3> tops = new ArrayList<>();
	private final List<Double> bulges = new ArrayList<>(); // sideways swing of the jump onto each top
	private Vec3 courseAt, from, to;
	private double bulge;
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
		if (rest > 0) rest--;
		working = false;

		Config c = CheeseBuddy.config;
		Kind asked = request;
		request = Kind.NONE;
		if (asked != Kind.NONE) {
			stop();
			rest = 0;
			if (asked == Kind.HOUSE && built > 0 && built >= house.size()) dropHouse();
			if (asked == Kind.PARKOUR) dropCourse();
			begin(asked, mover, owner);
		} else if (doing == Kind.NONE && c.idleFun && rest == 0 && idle > c.idleDelay * 20) {
			boolean unfinished = houseAt == null || built < house.size();
			begin(unfinished && !preferParkour ? Kind.HOUSE : Kind.PARKOUR, mover, owner);
		}
		if (doing == Kind.NONE) return null;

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
		Vec3 at = from.lerp(to, u).add(0, arc, Math.sin(Math.PI * u) * bulge);
		if (u >= 1) land();
		return at;
	}

	List<Block> blocks() {
		List<Block> all = new ArrayList<>(house.subList(0, Math.min(built, house.size())));
		all.addAll(course);
		if (built < house.size()) all.addAll(pile);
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
	}

	private void dropHouse() {
		if (doing == Kind.HOUSE) stop();
		house.clear();
		pile.clear();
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
		pile.clear();
		// A different building from last time.
		building = building < 0 ? random.nextInt(4) : (building + 1 + random.nextInt(3)) % 4;
		switch (building) {
			case 0 -> cottage();
			case 1 -> tower();
			case 2 -> well();
			default -> igloo();
		}
		Vec3 corner = houseAt.add(unit * 3.2, 0, unit * 3.2);
		String material = house.get(house.size() / 2).texture();
		for (int i = 0; i < 3; i++) {
			pile.add(new Block(corner.add((i % 2) * unit * 0.6, (i / 2) * unit * 0.6, 0), unit * 0.6f, unit * 0.6f, material));
		}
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

	/** Fetch a block from the pile, carry it round to the right side, place it, repeat. */
	private Vec3 build(Vec3 pos) {
		if (built >= house.size()) {
			stop();
			rest = 100;
			return null;
		}
		double ring = unit * 3.4;
		Vec3 goal;
		if (carrying == null) {
			goal = houseAt.add(ring, 0, ring);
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

	private void pad(Vec3 top, double swing, float wide, String texture) {
		tops.add(top);
		bulges.add(swing);
		course.add(new Block(top.add(-wide / 2, -0.2, -wide / 2), wide, 0.2f, texture));
	}

	private boolean planCourse(Mover mover, Vec3 owner) {
		dropCourse();
		double u = Math.clamp(mover.tall(), 0.5, 2.0);
		// 0 spiral, 1 staircase, 2 neos ending in a triple, 3 long jumps
		style = style < 0 ? random.nextInt(4) : (style + 1 + random.nextInt(3)) % 4;
		courseAt = spot(mover, owner, 0.4, 1);
		if (courseAt == null) return false;
		float wide = (float) Math.clamp(mover.half() * 2.2, 0.4, 1.5);
		if (style == 0) {
			double[] heights = {0.3, 0.7, 1.1, 1.5, 1.1, 1.6, 0.9, 0.4};
			for (int i = 0; i < heights.length; i++) {
				pad(courseAt.add(Math.cos(i * Math.PI / 4) * 2 * u, heights[i] * u, Math.sin(i * Math.PI / 4) * 2 * u),
						0, wide, i % 2 == 0 ? "emerald_block" : "gold_block");
			}
		} else if (style == 1) {
			for (int i = 0; i < 7; i++) pad(courseAt.add((i - 3) * 1.2 * u, (0.4 + i * 0.4) * u, 0), 0, wide, "bricks");
		} else if (style == 2) {
			double x = -4.5 * u;
			pad(courseAt.add(x, u, 0), 0, wide, "diamond_block");
			float block = (float) (0.6 * u);
			for (int gap = 1; gap <= 3; gap++) {
				double next = x + (gap + 1) * block + wide / 2;
				// The wall it has to swing around.
				for (int i = 0; i < gap; i++) {
					double wx = (x + next) / 2 + (i - gap / 2.0) * block;
					for (int y = 0; y < 5; y++) {
						course.add(new Block(courseAt.add(wx, y * block, -block / 2), block, block, "stone_bricks"));
					}
				}
				x = next;
				pad(courseAt.add(x, u, 0), 1.3 * u + wide / 2, wide, "diamond_block");
			}
		} else {
			double x = -5 * u;
			for (int i = 0; i < 5; i++) {
				pad(courseAt.add(x, 0.8 * u, 0), 0, wide, "quartz_block_side");
				x += (1.5 + i * 0.35) * u;
			}
		}
		for (Vec3 top : tops) {
			if (!mover.free(top.x, top.y, top.z)) {
				dropCourse();
				return false;
			}
		}
		step = 0;
		return true;
	}

	private Vec3 parkour(Vec3 pos) {
		Vec3 first = tops.get(0);
		Vec3 start = new Vec3(first.x, courseAt.y, first.z);
		if (jumping) return start;
		if (flat(pos, start) < 0.8 && Math.abs(pos.y - start.y) < 1.2) {
			step = 0;
			jumping = true;
			jump(pos, first, 12, 0);
		}
		return start;
	}

	private void jump(Vec3 a, Vec3 b, int ticks, double swing) {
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
			jump(to, tops.get(step), 16, 0);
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
			jump(here, new Vec3(here.x, courseAt.y, here.z), 12, 0);
			return;
		}
		Vec3 next = tops.get(step);
		double swing = bulges.get(step);
		// The triple neo is hard, so it misses that one more often.
		if (random.nextInt(style == 2 && step == 3 ? 3 : 9) == 0) {
			missed = true;
			jump(here, new Vec3((here.x + next.x) / 2, courseAt.y, (here.z + next.z) / 2 + swing), 35, 0);
		} else {
			jump(here, next, swing > 0 ? 16 : 12, swing);
		}
	}
}
