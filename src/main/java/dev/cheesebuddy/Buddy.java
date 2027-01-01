package dev.cheesebuddy;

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
	float yaw, lastYaw, roll, lastRoll;
	int age;
	private ClientLevel level;

	void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			pos = null;
			level = null;
			return;
		}
		if (client.isPaused()) {
			lastPos = pos;
			lastYaw = yaw;
			lastRoll = roll;
			return;
		}
		Config c = CheeseBuddy.config;
		double facing = Math.toRadians(player.getYRot());
		double fx = -Math.sin(facing), fz = Math.cos(facing);
		double x = player.getX() - fx * c.distance - fz * c.side;
		double z = player.getZ() - fz * c.distance + fx * c.side;
		boolean floating = c.mode.equals("float");
		double y = floating ? player.getY() + c.height : groundY(client.level, x, player.getY(), z);
		Vec3 target = new Vec3(x, y, z);
		age++;

		if (pos == null || level != client.level || pos.distanceToSqr(target) > 144) {
			level = client.level;
			pos = lastPos = target;
			return;
		}
		lastPos = pos;
		lastYaw = yaw;
		lastRoll = roll;

		Vec3 step = target.subtract(pos).scale(c.speed);
		pos = pos.add(step);
		double moved = Math.sqrt(step.x * step.x + step.z * step.z);
		if (moved > 0.01) {
			float wanted = (float) Math.atan2(step.x, step.z);
			float turn = (float) Math.IEEEremainder(wanted - yaw, Math.PI * 2);
			yaw += turn * 0.4f;
			roll += (float) (moved / (c.size / 2));
		}
	}

	/** Top of the highest solid surface near the player's feet. */
	private static double groundY(ClientLevel level, double x, double feet, double z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dy = 1; dy >= -4; dy--) {
			p.set(Math.floor(x), Math.floor(feet) + dy, Math.floor(z));
			VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
			if (!shape.isEmpty()) {
				double top = p.getY() + shape.max(Direction.Axis.Y);
				if (top <= feet + 1.1) return top;
			}
		}
		return feet;
	}
}
