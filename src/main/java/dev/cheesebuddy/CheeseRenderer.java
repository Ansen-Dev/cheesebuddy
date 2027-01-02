package dev.cheesebuddy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A chubby wheel of diameter 1, centred on the origin, with its face towards +Z. */
class CheeseRenderer {
	private static final int SEGMENTS = 36;
	private static final float R = 0.5f, W = 0.22f; // radius, half thickness

	static void render(LevelRenderContext context, Buddy buddy) {
		Minecraft client = Minecraft.getInstance();
		Config c = buddy.look;
		if (c == null || !c.enabled || buddy.pos == null || client.level == null || client.player == null) return;
		// Only draw while its player is around and visible.
		if (!(client.level.getPlayerByUUID(buddy.ownerId) instanceof AbstractClientPlayer owner)
				|| owner.isSpectator() || owner.isInvisible()) return;

		float t = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float time = buddy.age + t;
		float moving = Mth.lerp(t, buddy.lastMoving, buddy.moving);
		Vec3 p = buddy.lastPos.lerp(buddy.pos, t);
		Vec3 camera = context.levelState().cameraRenderState.pos;
		int light = LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(p.x, p.y + 0.5, p.z));
		boolean mini = c.mode == Mode.MINI_ME;
		Props.blocks(context, buddy.blocks, camera);
		if (buddy.site != null) Warehouse.render(context, buddy.site, camera);
		boolean busy = buddy.busy || buddy.falling || buddy.scales > 0;
		Identifier texture = Identifier.fromNamespaceAndPath("cheesebuddy",
				"textures/" + c.type.name().toLowerCase(Locale.ROOT) + ".png");
		// With tricks off, the mini me just walks (and still floats if that pose is picked).
		Pose pose = busy || mini && !c.miniTricks && c.pose != Pose.FLOAT ? Pose.ROLL : c.pose;

		float lift = 0, squash = 1;
		float turnX = 0, turnY = 0, turnZ = 0; // degrees
		switch (pose) {
			case HOP -> {
				float bounce = Math.abs(Mth.sin(time * 0.35f));
				lift = c.bounciness > 0 ? 0 : bounce * 0.35f * moving;
				squash = 1 + Mth.sin(time * 0.15f) * 0.04f + (c.bounciness > 0 ? 0 : (bounce - 0.6f) * 0.2f * moving);
			}
			case FLOAT -> {
				lift = Mth.sin(time * 0.1f) * 0.12f;
				turnZ = Mth.sin(time * 0.07f) * 10;
			}
			case BARREL -> {
				float cycle = time % 40;
				if (moving > 0.3f) {
					turnZ = (time * 18) % 360;
					lift = 0.3f;
				} else if (cycle < 16) {
					turnZ = 360 * cycle / 16;
					lift = Mth.sin(Mth.PI * cycle / 16) * 0.5f;
				}
			}
			case SPIN -> {
				turnY = (time * 24) % 360;
				lift = 0.05f + Math.abs(Mth.sin(time * 0.1f)) * 0.08f;
			}
			case WOBBLE -> turnZ = Mth.sin(time * 0.3f) * 20;
			case FLIP -> {
				float cycle = time % 50;
				if (cycle < 18) {
					lift = Mth.sin(Mth.PI * cycle / 18) * 0.9f;
					turnX = -360 * cycle / 18;
				} else {
					squash = 1 + Mth.sin(time * 0.2f) * 0.05f;
				}
			}
			case SLEEP -> squash = 1 + Mth.sin(time * 0.08f) * 0.08f;
			case ROLL -> {}
		}

		float b = c.bounciness;
		if (buddy.swimming) {
			// Gentle bob and rock instead of hopping.
			lift = Mth.sin(time * 0.15f) * 0.04f;
			squash = 1;
			turnX = 0;
			turnZ = Mth.sin(time * 0.2f) * 8;
		} else if (b > 0 && pose != Pose.SLEEP && !busy) {
			float m = Mth.clamp(moving, 0, 1);
			// Springy hops while moving: stretched in the air, squashed on landing.
			float hop = Math.abs(Mth.sin(time * 0.55f));
			lift += hop * 0.3f * b * m;
			squash += (hop - 0.5f) * 0.3f * b * m;
			if (mini || pose != Pose.ROLL) turnZ += Mth.sin(time * 0.55f) * 9 * b * m; // waddle
			// Breathing while idle, with a happy jump every 6 seconds.
			squash += Mth.sin(time * 0.2f) * 0.04f * b * (1 - m);
			float u = (time % 120) / 20;
			if (u < 1 && m < 0.2f) {
				float jump = Mth.sin(Mth.PI * u);
				lift += jump * 0.4f * b;
				squash += jump * 0.15f * b;
				if ((int) (time / 120) % 2 == 1) turnY += 360 * u; // every other jump spins
			}
			squash = Mth.clamp(squash, 0.7f, 1.35f);
		}

		boolean flat = !mini && pose.flat();
		if (flat) {
			// Keep a tumbling flat wheel from cutting through the floor.
			float angle = turnZ * Mth.DEG_TO_RAD;
			lift = Math.max(lift, R * Math.abs(Mth.sin(angle)) + W * Math.abs(Mth.cos(angle)) - W);
		}

		PoseStack stack = context.poseStack();
		stack.pushPose();
		stack.translate(p.x - camera.x, p.y - camera.y, p.z - camera.z);
		float yaw = Mth.rotLerpRad(t, buddy.lastYaw, buddy.yaw);

		// Extras are placed before the model's own transforms, so they stay level.
		float size = mini ? c.miniSize : c.size;
		float headTop = mini ? (c.chibi ? (13.2f + 8 * c.headSize) / 16 * 0.9375f : 1.875f) : (flat ? 2 * W : 1);
		float waist = mini ? 0.6f : (flat ? W : 0.4f);
		if (buddy.swimming) {
			stack.pushPose();
			stack.translate(0, (lift + waist) * size, 0);
			Props.ring(context, stack, texture, light, (mini ? 0.45f : 0.62f) * size);
			stack.popPose();
		}
		if (buddy.falling) {
			stack.pushPose();
			stack.translate(0, (lift + headTop) * size, 0);
			stack.mulPose(Axis.YP.rotation(yaw));
			float head = mini ? (c.chibi ? 0.47f * c.headSize : 0.47f) : 0.6f;
			Props.hat(context, stack, texture, light, head * size, time);
			stack.popPose();
		}

		if (buddy.scales > 0) {
			float head = mini ? (c.chibi ? 0.47f * c.headSize : 0.47f) : 0.4f;
			stack.pushPose();
			stack.translate(0, lift * size, 0);
			stack.mulPose(Axis.YP.rotation(yaw));
			stack.scale(size, size, size);
			Props.godzilla(context, stack, texture, light, buddy.scales, headTop,
					mini ? 0.12f : 0.22f, mini ? head / 2 : 0.22f, time);
			if (buddy.breathing()) {
				stack.translate(0, mini ? headTop - head * 0.75f : headTop * 0.35f, mini ? head / 2 + 0.05f : 0.5f);
				Props.fire(context, stack, texture, time);
			}
			stack.popPose();
		}

		String held = buddy.carrying;
		if (held != null) {
			float block = (mini ? 0.5f : 0.45f) * size;
			stack.pushPose();
			stack.translate(0, (lift + (mini ? 0.55f : headTop)) * size, 0);
			stack.mulPose(Axis.YP.rotation(yaw));
			// In front of the mini me's hands, or balanced on top of the wheel.
			stack.translate(-block / 2, 0, mini ? 0.25f * size : -block / 2);
			Props.cube(context, stack, held, light, block);
			stack.popPose();
		}

		if (mini) {
			MiniMe.render(context, buddy, owner, stack, t, light, yaw, lift, squash, turnX, turnY, turnZ, pose == Pose.SLEEP);
			stack.popPose();
			return;
		}

		boolean blink = pose == Pose.SLEEP || buddy.age % 90 < 4;
		boolean face = c.face, bite = c.bite, front = c.frontEyes;

		stack.mulPose(Axis.YP.rotation(yaw));
		stack.scale(c.size, c.size, c.size);
		// Squash from the ground up, then turn around the middle of the wheel.
		stack.translate(0, lift, 0);
		stack.scale(2 - squash, squash, 2 - squash);
		stack.translate(0, flat ? W : R, 0);
		stack.mulPose(Axis.YP.rotationDegrees(turnY));
		stack.mulPose(Axis.XP.rotationDegrees(turnX));
		stack.mulPose(Axis.ZP.rotationDegrees(turnZ));
		if (pose == Pose.ROLL) stack.mulPose(Axis.XP.rotation(Mth.lerp(t, buddy.lastRoll, buddy.roll)));
		// Axle sideways when rolling, or when the rind is the front.
		boolean sideways = pose == Pose.ROLL || (front && !flat);

		stack.pushPose();
		if (sideways) stack.mulPose(Axis.YP.rotationDegrees(90));
		if (flat) stack.mulPose(Axis.XP.rotationDegrees(90));
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(texture),
				(matrix, buffer) -> wheel(matrix, buffer, light, bite));
		stack.popPose();

		if (face) {
			stack.pushPose();
			boolean bothSides = pose == Pose.ROLL && !front && !flat;
			if (bothSides) stack.mulPose(Axis.YP.rotationDegrees(90));
			context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(texture), (matrix, buffer) -> {
				if (flat) face(matrix, buffer, light, R + 0.01f, 0.24f, 0.02f, blink, 1);
				else if (front) face(matrix, buffer, light, R + 0.006f, 0.19f, -0.02f, blink, 1);
				else face(matrix, buffer, light, W + 0.006f, 0.3f, -0.04f, blink, 1);
				if (bothSides) face(matrix, buffer, light, -W - 0.006f, 0.3f, -0.04f, blink, -1);
			});
			stack.popPose();
		}
		stack.popPose();
	}

	private static float radius(float degrees, boolean bite) {
		if (!bite || degrees < 30 || degrees >= 90) return R;
		// Three little scallops, like someone had a nibble.
		return R - 0.04f - 0.07f * Mth.sin(((degrees - 30) % 20) / 20 * Mth.PI);
	}

	private static void wheel(PoseStack.Pose pose, VertexConsumer buffer, int light, boolean bite) {
		// Rounded profile from back to front: depth and how far out it reaches.
		float[] depth = {-W, -W * 0.65f, W * 0.65f, W};
		float[] reach = {0.86f, 1, 1, 0.86f};
		float[] lean = {-0.9f, -0.35f, 0.35f, 0.9f};
		for (int i = 0; i < SEGMENTS; i++) {
			float da = i * 360f / SEGMENTS, db = (i + 1) * 360f / SEGMENTS;
			float a = da * Mth.DEG_TO_RAD, b = db * Mth.DEG_TO_RAD;
			float ra = radius(da, bite), rb = radius(db, bite);
			float ax = Mth.sin(a) * ra, ay = Mth.cos(a) * ra;
			float bx = Mth.sin(b) * rb, by = Mth.cos(b) * rb;

			for (int side = -1; side <= 1; side += 2) {
				Vertex centre = new Vertex(0, 0, side * W, 0.25f, 1f / 3);
				Vertex one = flatVertex(ax * 0.86f, ay * 0.86f, side * W);
				Vertex two = flatVertex(bx * 0.86f, by * 0.86f, side * W);
				quad(pose, buffer, light, new Vector3f(0, 0, side), centre, one, two, two);
			}

			float u = 0.5f + (i % 6) / 12f, u2 = u + 1 / 12f;
			for (int j = 0; j < 3; j++) {
				float v = j / 9f, v2 = (j + 1) / 9f;
				Vector3f facing = new Vector3f(Mth.sin((a + b) / 2), Mth.cos((a + b) / 2), 0);
				// Each corner gets its own normal, so light fades smoothly around the rind.
				quad(pose, buffer, light, facing,
						new Vertex(ax * reach[j], ay * reach[j], depth[j], u, v, curve(a, lean[j])),
						new Vertex(ax * reach[j + 1], ay * reach[j + 1], depth[j + 1], u, v2, curve(a, lean[j + 1])),
						new Vertex(bx * reach[j + 1], by * reach[j + 1], depth[j + 1], u2, v2, curve(b, lean[j + 1])),
						new Vertex(bx * reach[j], by * reach[j], depth[j], u2, v, curve(b, lean[j])));
			}
		}
	}

	private static Vector3f curve(float angle, float z) {
		return new Vector3f(Mth.sin(angle), Mth.cos(angle), z).normalize();
	}

	private static Vertex flatVertex(float x, float y, float z) {
		return new Vertex(x, y, z, 0.25f + x * 0.5f, 1f / 3 - y * 2f / 3);
	}

	/** The face is one see-through sticker: eyes open on the left half, shut on the right. */
	private static void face(PoseStack.Pose pose, VertexConsumer buffer, int light, float z, float half, float y,
			boolean blink, int direction) {
		float u = blink ? 0.5f : 0, u2 = u + 0.5f;
		float w = half * direction, h = half / 2;
		quad(pose, buffer, light, new Vector3f(0, 0, direction),
				new Vertex(-w, y - h, z, u, 1), new Vertex(w, y - h, z, u2, 1),
				new Vertex(w, y + h, z, u2, 2f / 3), new Vertex(-w, y + h, z, u, 2f / 3));
	}

	private record Vertex(float x, float y, float z, float u, float v, Vector3f normal) {
		Vertex(float x, float y, float z, float u, float v) {
			this(x, y, z, u, v, null);
		}
	}

	/** Emits a quad wound to face along the normal. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int light, Vector3f n, Vertex a, Vertex b, Vertex c, Vertex d) {
		Vector3f ab = new Vector3f(b.x - a.x, b.y - a.y, b.z - a.z);
		Vector3f ac = new Vector3f(c.x - a.x, c.y - a.y, c.z - a.z);
		Vertex[] order = ab.cross(ac).dot(n) >= 0 ? new Vertex[] {a, b, c, d} : new Vertex[] {d, c, b, a};
		for (Vertex v : order) {
			buffer.addVertex(pose, v.x, v.y, v.z).setColor(-1).setUv(v.u, v.v)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light);
			Vector3f normal = v.normal == null ? n : v.normal;
			buffer.setNormal(pose, normal.x, normal.y, normal.z);
		}
	}
}
