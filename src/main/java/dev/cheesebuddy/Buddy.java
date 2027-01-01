package dev.cheesebuddy;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Position and animation only. No entity is spawned, so the server never knows. */
class Buddy {
	Vec3 pos, lastPos;
	float yaw, lastYaw, roll, lastRoll, moving, lastMoving;
	int age;
	float stride, lastStride; // mini me leg swing
	private ClientLevel level;
	private final Random random = new Random();
	private double roamX, roamZ; // offset from the player
	private int roamTicks;

	void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			pos = null;
			level = null;
			return;
		}
		lastPos = pos;
		lastYaw = yaw;
		lastRoll = roll;
		lastMoving = moving;
		lastStride = stride;
		if (client.isPaused()) return;

		Config c = CheeseBuddy.config;
		age++;
		boolean floating = c.pose == Pose.FLOAT;

		if (pos == null || level != client.level || pos.distanceToSqr(player.getX(), player.getY(), player.getZ()) > 400) {
			level = client.level;
			pos = lastPos = new Vec3(player.getX() + 1, player.getY(), player.getZ() + 1);
			roamTicks = 0;
			return;
		}

		double x, z;
		if (c.freeRoam) {
			double fromPlayer = Math.hypot(pos.x - player.getX(), pos.z - player.getZ());
			if (--roamTicks <= 0 || fromPlayer > c.roamRadius + 2) pickSpot(c.roamRadius);
			x = player.getX() + roamX;
			z = player.getZ() + roamZ;
		} else {
			double facing = Math.toRadians(player.getYRot());
			double fx = -Math.sin(facing), fz = Math.cos(facing);
			x = player.getX() - fx * c.distance - fz * c.side;
			z = player.getZ() - fz * c.distance + fx * c.side;
		}

		double dx = (x - pos.x) * c.speed, dz = (z - pos.z) * c.speed;
		double length = Math.hypot(dx, dz);
		if (c.pose == Pose.SLEEP && Math.hypot(x - pos.x, z - pos.z) < 5) {
			dx = dz = length = 0; // naps until left behind
		} else if (c.freeRoam) {
			// Stroll when roaming, hurry when the player gets away.
			boolean behind = Math.hypot(pos.x - player.getX(), pos.z - player.getZ()) > c.roamRadius + 2;
			double max = behind ? c.speed : 0.03 + c.speed * 0.2;
			if (length > max) {
				dx *= max / length;
				dz *= max / length;
				length = max;
			}
		}

		double nx = pos.x + dx, nz = pos.z + dz;
		double reference = c.freeRoam ? pos.y : player.getY();
		double ground = groundY(client.level, nx, reference, nz, player.getY());
		if (c.freeRoam && solid(client.level, nx, ground + 0.3, nz)) {
			if (Math.abs(pos.y - player.getY()) < 2) {
				pickSpot(c.roamRadius); // walked into a wall
				nx = pos.x;
				nz = pos.z;
				ground = pos.y;
				length = 0;
			} else {
				ground = player.getY();
			}
		}
		double wantedY = floating ? player.getY() + c.height : ground;
		pos = new Vec3(nx, pos.y + (wantedY - pos.y) * 0.4, nz);

		moving += ((float) Math.min(1, length * 12) - moving) * 0.3f;

		// A rolling wheel or walking mini me faces where it is going. Otherwise it looks at you.
		boolean walking = length > 0.01 && (c.mode == Mode.MINI_ME || c.pose == Pose.ROLL);
		double lookX = walking ? dx : player.getX() - pos.x, lookZ = walking ? dz : player.getZ() - pos.z;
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

	private void pickSpot(float radius) {
		double angle = random.nextDouble() * Math.PI * 2;
		double reach = 1 + random.nextDouble() * Math.max(0, radius - 1);
		roamX = Math.cos(angle) * reach;
		roamZ = Math.sin(angle) * reach;
		roamTicks = 60 + random.nextInt(120);
	}

	private static boolean solid(ClientLevel level, double x, double y, double z) {
		BlockPos p = BlockPos.containing(x, y, z);
		VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
		return !shape.isEmpty() && p.getY() + shape.max(Direction.Axis.Y) > y;
	}

	/** Top of the highest solid surface near the reference height. */
	private static double groundY(ClientLevel level, double x, double reference, double z, double fallback) {
		for (int dy = 1; dy >= -4; dy--) {
			BlockPos p = BlockPos.containing(x, reference + dy, z);
			VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
			if (!shape.isEmpty()) {
				double top = p.getY() + shape.max(Direction.Axis.Y);
				if (top <= reference + 1.1) return top;
			}
		}
		return fallback;
	}
}
