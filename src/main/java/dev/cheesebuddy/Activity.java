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
	private Vec3 houseAt; // centre of the floor
	private float unit;
	private int built;

	private final List<Block> course = new ArrayList<>();
	private final List<Vec3> tops = new ArrayList<>();
	private Vec3 courseAt, from, to;
	private int step, clock, length, pause, linger;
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
		Vec3 at = from.lerp(to, u).add(0, arc, 0);
		if (u >= 1) land();
		return at;
	}

	List<Block> blocks() {
		List<Block> all = new ArrayList<>(house.subList(0, Math.min(built, house.size())));
		all.addAll(course);
		return all;
	}

	void stop() {
		doing = Kind.NONE;
		jumping = working = missed = false;
		face = null;
	}

	void clear() {
		stop();
		dropHouse();
		dropCourse();
	}

	private void dropHouse() {
		if (doing == Kind.HOUSE) stop();
		house.clear();
		houseAt = null;
		built = 0;
	}

	private void dropCourse() {
		if (doing == Kind.PARKOUR) stop();
		course.clear();
		tops.clear();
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
		houseAt = spot(mover, owner, unit * 3.5, unit * 7);
		if (houseAt == null) return false;
		built = 0;
		house.clear();
		for (int y = 0; y < 4; y++) {
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					boolean edge = Math.abs(x) == 2 || Math.abs(z) == 2;
					if (y == 0) part(x, y, z, "cobblestone");
					else if (edge) {
						if (x == 0 && z == 2 && y < 3) continue; // doorway
						if (Math.abs(x) == 2 && Math.abs(z) == 2) part(x, y, z, "oak_log");
						else part(x, y, z, y == 2 && (x == 0 || z == 0) ? "glass" : "oak_planks");
					}
				}
			}
		}
		for (int layer = 0; layer < 3; layer++) {
			int r = 2 - layer;
			for (int x = -r; x <= r; x++) {
				for (int z = -r; z <= r; z++) part(x, 4 + layer, z, "spruce_planks");
			}
		}
		return true;
	}

	private void part(int x, int y, int z, String texture) {
		house.add(new Block(houseAt.add((x - 0.5) * unit, y * unit, (z - 0.5) * unit), unit, unit, texture));
	}

	private Vec3 build(Vec3 pos) {
		if (built >= house.size()) {
			stop();
			rest = 100;
			return null;
		}
		Vec3 stand = houseAt.add(0, 0, unit * 3.4); // outside the front door
		face = houseAt;
		if (flat(pos, stand) < 0.8) {
			working = true;
			if (++clock % 7 == 0) built++;
		}
		return stand;
	}

	private boolean planCourse(Mover mover, Vec3 owner) {
		dropCourse();
		double scale = Math.clamp(mover.tall(), 0.5, 2.0);
		double ring = 2 * scale;
		courseAt = spot(mover, owner, 0.4, 1);
		if (courseAt == null) return false;
		double[] heights = {0.3, 0.7, 1.1, 1.5, 1.1, 1.6, 0.9, 0.4};
		String[] looks = {"emerald_block", "gold_block", "diamond_block", "bricks"};
		float wide = (float) Math.clamp(mover.half() * 2.2, 0.4, 1.5);
		for (int i = 0; i < heights.length; i++) {
			Vec3 top = courseAt.add(Math.cos(i * Math.PI / 4) * ring, heights[i] * scale, Math.sin(i * Math.PI / 4) * ring);
			if (!mover.free(top.x, top.y, top.z)) {
				dropCourse();
				return false;
			}
			tops.add(top);
			course.add(new Block(top.add(-wide / 2, -0.2, -wide / 2), wide, 0.2f, looks[i % looks.length]));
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
			jump(pos, tops.get(0), 12);
		}
		return start;
	}

	private void jump(Vec3 a, Vec3 b, int ticks) {
		from = a;
		to = b;
		clock = 0;
		length = ticks;
		pause = 4;
	}

	private void land() {
		if (missed) {
			missed = false; // floated down, now have another go at the same block
			jump(to, tops.get(step), 16);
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
			jump(here, new Vec3(here.x, courseAt.y, here.z), 12);
		} else if (random.nextInt(8) == 0) {
			Vec3 next = tops.get(step);
			missed = true;
			jump(here, new Vec3((here.x + next.x) / 2, courseAt.y, (here.z + next.z) / 2), 35);
		} else {
			jump(here, tops.get(step), 12);
		}
	}
}
