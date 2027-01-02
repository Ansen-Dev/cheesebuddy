package dev.cheesebuddy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Position and animation only. No entity is spawned, so the server never knows. */
class Buddy {
	Vec3 pos, lastPos;
	float yaw, lastYaw, roll, lastRoll, moving, lastMoving;
	int age;
	float stride, lastStride; // mini me leg swing
	private ClientLevel level;
	private final Random random = new Random();
	private int roamTicks;
	boolean swimming;
	private double fall; // vertical speed
	private int stuck;
	private int airTicks, idle;
	boolean falling;
	final Activity activity = new Activity();
	private Vec3 lastOwner, roam;

	// What the renderer needs. Filled in locally, or from the server for other players.
	Config look;
	UUID ownerId;
	List<Activity.Block> blocks = List.of();
	String carrying;
	boolean busy, working;

	// Latest values received for another player's buddy.
	Vec3 goal;
	float goalYaw, goalRoll, goalMoving, goalStride;
	int silent;

	Buddy() {}

	Buddy(UUID owner) {
		ownerId = owner;
	}

	/** Eases another player's buddy towards what we last heard. */
	void follow() {
		if (goal == null) return;
		age++;
		lastPos = pos == null || pos.distanceToSqr(goal) > 100 ? goal : pos;
		pos = lastPos.lerp(goal, 0.5);
		lastYaw = yaw;
		yaw += (float) Math.IEEEremainder(goalYaw - yaw, Math.PI * 2) * 0.5f;
		lastRoll = roll;
		roll = goalRoll;
		lastMoving = moving;
		moving = goalMoving;
		lastStride = stride;
		stride = goalStride;
	}
	private List<Vec3> path = List.of();

	void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			pos = null;
			level = null;
			activity.clear();
			return;
		}
		lastPos = pos;
		lastYaw = yaw;
		lastRoll = roll;
		lastMoving = moving;
		lastStride = stride;
		if (client.isPaused()) return;

		Config c = CheeseBuddy.config;
		look = c;
		ownerId = player.getUUID();
		age++;
		boolean floating = c.pose == Pose.FLOAT;
		boolean mini = c.mode == Mode.MINI_ME;
		Vec3 owner = new Vec3(player.getX(), player.getY(), player.getZ());
		idle = lastOwner != null && owner.distanceToSqr(lastOwner) < 0.002 ? idle + 1 : 0;
		lastOwner = owner;
		Mover mover = new Mover(client.level,
				Math.min(1.5, mini ? c.miniSize * 0.35 : c.size * 0.4),
				Math.max(0.2, mini ? c.miniSize * 1.6 : c.size * 0.95));
		// A giant buddy in a tight space shrinks its collision so it can still follow.
		if (!mover.free(owner.x, owner.y, owner.z)) mover = new Mover(client.level, 0.3, 1);

		// Start beside you, and come back if it is lost, stuck or trapped inside a block.
		if (pos == null || level != client.level || pos.distanceToSqr(owner) > 400 || stuck > 60
				|| !mover.free(pos.x, pos.y, pos.z)) {
			level = client.level;
			pos = lastPos = owner;
			path = List.of();
			roam = null;
			stuck = 0;
			fall = 0;
			return;
		}

		double x, z;
		if (c.freeRoam) {
			// Wanders between spots in the world. Your steps only matter once you get too far.
			if (roam == null || --roamTicks <= 0 || Math.hypot(roam.x - owner.x, roam.z - owner.z) > c.roamRadius) {
				pickSpot(owner, c.roamRadius);
			}
			boolean tooFar = Math.hypot(pos.x - owner.x, pos.z - owner.z) > c.roamRadius + 2;
			x = tooFar ? owner.x : roam.x;
			z = tooFar ? owner.z : roam.z;
		} else {
			double facing = Math.toRadians(player.getYRot());
			double fx = -Math.sin(facing), fz = Math.cos(facing);
			double behind = c.distance + mover.half();
			x = player.getX() - fx * behind - fz * c.side;
			z = player.getZ() - fz * behind + fx * c.side;
		}
		Vec3 target = new Vec3(x, player.getY(), z);
		// The spot can be inside a wall. Head for you instead.
		if (!mover.free(target.x, target.y + 0.05, target.z)) target = owner;

		Vec3 job = activity.update(mover, owner, pos, idle);
		if (job != null) target = job;
		Vec3 jump = activity.jumpPosition();
		share();
		if (jump != null) {
			hop(jump, c);
			return;
		}

		double away = Math.hypot(target.x - pos.x, target.z - pos.z);
		swimming = mover.water(pos.x, pos.y + 0.2, pos.z);

		// Go straight if the way is clear, otherwise follow a path round the obstacle.
		Vec3 next = target;
		if (away > 0.3 && !(floating && job == null) && !mover.straight(pos, target)) {
			if (age % 10 == 0 || path.isEmpty()) path = new ArrayList<>(mover.path(pos, target));
			while (!path.isEmpty() && Math.hypot(path.get(0).x - pos.x, path.get(0).z - pos.z) < 0.25
					&& Math.abs(path.get(0).y - pos.y) < 0.8) path.remove(0);
			if (!path.isEmpty()) next = path.get(0);
		} else {
			path = List.of();
		}

		double speed = Math.min(0.5, away * c.speed);
		if (job != null || c.freeRoam && Math.hypot(pos.x - player.getX(), pos.z - player.getZ()) <= c.roamRadius + 2) {
			speed = Math.min(speed, 0.03 + c.speed * 0.2);
		}
		if (swimming) speed *= 0.6;
		if (away < 0.15 || (c.pose == Pose.SLEEP && job == null && away < 5)) speed = 0;

		double nextX = next.x - pos.x, nextZ = next.z - pos.z, nextAway = Math.hypot(nextX, nextZ);
		if (next != target) speed = Math.min(Math.max(speed, 0.15), nextAway);
		double dx = nextAway > 0.001 ? nextX / nextAway * speed : 0;
		double dz = nextAway > 0.001 ? nextZ / nextAway * speed : 0;

		boolean grounded = !mover.free(pos.x, pos.y - 0.05, pos.z);
		airTicks = !grounded && !swimming && !floating && fall < 0 ? airTicks + 1 : 0;
		falling = airTicks > 6;
		if (floating && job == null) {
			fall = Math.clamp((player.getY() + c.height - pos.y) * 0.3, -0.5, 0.5);
		} else if (swimming) {
			// Dive when you dive, otherwise paddle with its head above the surface.
			boolean surface = !mover.water(pos.x, pos.y + mover.tall() * 0.38, pos.z);
			double rise = player.isUnderWater() ? Math.clamp((next.y - pos.y) * 0.2, -0.15, 0.15)
					: surface ? Math.sin(age * 0.15) * 0.01 : 0.12;
			fall = rise;
		} else {
			// The propeller hat slows long falls.
			fall = Math.max(fall - 0.06, falling ? -0.12 : -0.6);
		}

		Vec3 moved = mover.slide(pos, dx, 0, 0);
		moved = mover.slide(moved, 0, 0, dz);
		// Blocked sideways: hop up, or climb out of the water.
		if (speed > 0.02 && Math.hypot(moved.x - pos.x, moved.z - pos.z) < speed * 0.5) {
			if (swimming) fall = 0.25;
			else if (grounded && mover.free(pos.x + dx, pos.y + 1.1, pos.z + dz)) fall = 0.4;
		}
		Vec3 end = mover.slide(moved, 0, fall, 0);
		if (Math.abs(end.y - moved.y - fall) > 0.001) fall = 0; // landed or bumped its head

		double length = Math.hypot(end.x - pos.x, end.z - pos.z);
		stuck = away > 1.5 && speed > 0 && end.distanceToSqr(pos) < 0.0004 ? stuck + 1 : 0;
		if (player.getY() - end.y > 8 && player.onGround()) stuck = 100; // fell a long way behind
		pos = end;

		moving += ((float) Math.min(1, length * 12) - moving) * 0.3f;

		// A rolling wheel or walking mini me faces where it is going. Otherwise it looks at you.
		boolean walking = length > 0.01 && (c.mode == Mode.MINI_ME || c.pose == Pose.ROLL);
		Vec3 look = activity.face != null ? activity.face : owner;
		double lookX = walking ? dx : look.x - pos.x, lookZ = walking ? dz : look.z - pos.z;
		float wanted = (float) Math.atan2(lookX, lookZ);
		yaw += (float) Math.IEEEremainder(wanted - yaw, Math.PI * 2) * 0.3f;

		if (length > 0.01) {
			roll += (float) (length / (c.size / 2));
		} else {
			// Settle upright so the face never stops sideways or upside down.
			float upright = (float) (Math.round(roll / (Math.PI * 2)) * Math.PI * 2);
			roll += (upright - roll) * 0.25f;
		}
		stride += (float) Math.min(1.5, length * 2 / c.miniSize);
	}

	private void share() {
		blocks = activity.blocks();
		carrying = activity.carrying;
		working = activity.working;
		busy = activity.doing != Activity.Kind.NONE;
	}

	/** Mid parkour: the jump decides where it is. */
	private void hop(Vec3 to, Config c) {
		double dx = to.x - pos.x, dz = to.z - pos.z, length = Math.hypot(dx, dz);
		if (length > 0.01) yaw += (float) Math.IEEEremainder(Math.atan2(dx, dz) - yaw, Math.PI * 2) * 0.5f;
		moving += ((float) Math.min(1, length * 12) - moving) * 0.3f;
		stride += (float) Math.min(1.5, length * 2 / c.miniSize);
		falling = activity.missed;
		swimming = false;
		fall = 0;
		airTicks = 0;
		stuck = 0;
		pos = to;
	}

	private void pickSpot(Vec3 owner, float radius) {
		double angle = random.nextDouble() * Math.PI * 2;
		double reach = 1 + random.nextDouble() * Math.max(0, radius - 1);
		roam = owner.add(Math.cos(angle) * reach, 0, Math.sin(angle) * reach);
		roamTicks = 80 + random.nextInt(160);
	}
}
