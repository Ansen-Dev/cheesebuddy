package dev.cheesebuddy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Block collision and path finding for a buddy of a given size. */
record Mover(ClientLevel level, double half, double tall) {
	boolean free(double x, double y, double z) {
		return level.noCollision(new AABB(x - half, y + 0.001, z - half, x + half, y + tall, z + half));
	}

	boolean water(double x, double y, double z) {
		return level.getFluidState(BlockPos.containing(x, y, z)).is(FluidTags.WATER);
	}

	/** Moves along one axis, stopping just short of anything solid. */
	Vec3 slide(Vec3 from, double dx, double dy, double dz) {
		int steps = 1 + (int) ((Math.abs(dx) + Math.abs(dy) + Math.abs(dz)) / 0.2);
		Vec3 at = from;
		double sx = dx / steps, sy = dy / steps, sz = dz / steps;
		for (int i = 0; i < steps; i++) {
			if (free(at.x + sx, at.y + sy, at.z + sz)) {
				at = at.add(sx, sy, sz);
				continue;
			}
			for (double part = 0.5; part > 0.05; part /= 2) {
				if (free(at.x + sx * part, at.y + sy * part, at.z + sz * part)) at = at.add(sx * part, sy * part, sz * part);
			}
			break;
		}
		return at;
	}

	/** True when it can walk straight there without hitting a wall or walking off a ledge. */
	boolean straight(Vec3 from, Vec3 to) {
		if (Math.abs(to.y - from.y) > 1.2) return false;
		double dx = to.x - from.x, dz = to.z - from.z;
		int steps = 1 + (int) (Math.hypot(dx, dz) / 0.25);
		for (int i = 1; i <= steps; i++) {
			double x = from.x + dx * i / steps, z = from.z + dz * i / steps;
			if (!free(x, from.y + 0.05, z)) return false;
			if (free(x, from.y - 1.1, z) && !water(x, from.y - 0.5, z)) return false;
		}
		return true;
	}

	/** Height it can stand or swim at inside this block, or NaN. */
	private double footing(BlockPos p) {
		double x = p.getX() + 0.5, z = p.getZ() + 0.5;
		for (double y = p.getY(); y < p.getY() + 1; y += 0.5) {
			if (free(x, y, z) && (water(x, y + 0.1, z) || !free(x, y - 0.1, z))) return y;
		}
		return Double.NaN;
	}

	private record Node(BlockPos pos, Node parent, int cost, double score) {}

	/** A* over blocks. Gives the way to the goal, or to the closest point it could find. */
	List<Vec3> path(Vec3 from, Vec3 to) {
		BlockPos start = BlockPos.containing(from.x, from.y + 0.01, from.z);
		BlockPos goal = BlockPos.containing(to.x, to.y + 0.01, to.z);
		PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.score, b.score));
		Map<BlockPos, Integer> seen = new HashMap<>();
		Node first = new Node(start, null, 0, 0), best = first;
		double bestLeft = Double.MAX_VALUE;
		open.add(first);
		seen.put(start, 0);
		for (int visited = 0; !open.isEmpty() && visited < 600; visited++) {
			Node node = open.poll();
			double left = Math.sqrt(node.pos.distSqr(goal));
			if (left < bestLeft) {
				bestLeft = left;
				best = node;
			}
			if (left < 1) break;
			for (Direction side : Direction.Plane.HORIZONTAL) {
				// Level first, then a jump up, then drops of up to three blocks. Water also allows straight up and down.
				for (int dy : new int[] {0, 1, -1, -2, -3}) {
					BlockPos next = node.pos.relative(side).above(dy);
					if (Double.isNaN(footing(next))) continue;
					// Don't drop or jump through a ceiling.
					BlockPos over = dy > 0 ? node.pos.above(dy) : node.pos.relative(side);
					if (dy != 0 && !free(over.getX() + 0.5, over.getY(), over.getZ() + 0.5)) continue;
					add(open, seen, node, next, goal);
					break;
				}
			}
			if (water(node.pos.getX() + 0.5, node.pos.getY() + 0.5, node.pos.getZ() + 0.5)) {
				for (BlockPos next : new BlockPos[] {node.pos.above(), node.pos.below()}) {
					if (!Double.isNaN(footing(next))) add(open, seen, node, next, goal);
				}
			}
		}
		List<Vec3> way = new ArrayList<>();
		for (Node node = best; node.parent != null; node = node.parent) {
			double y = footing(node.pos);
			way.add(0, new Vec3(node.pos.getX() + 0.5, Double.isNaN(y) ? node.pos.getY() : y, node.pos.getZ() + 0.5));
		}
		return way;
	}

	private static void add(PriorityQueue<Node> open, Map<BlockPos, Integer> seen, Node from, BlockPos next, BlockPos goal) {
		int cost = from.cost + 1;
		if (seen.getOrDefault(next, Integer.MAX_VALUE) <= cost) return;
		seen.put(next, cost);
		open.add(new Node(next, from, cost, cost + Math.sqrt(next.distSqr(goal))));
	}
}
