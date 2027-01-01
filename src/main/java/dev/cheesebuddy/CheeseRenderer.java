package dev.cheesebuddy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Draws a wheel of diameter 1 whose axle is the local X axis. */
class CheeseRenderer {
	private static final int SEGMENTS = 20;
	private static final float R = 0.5f, W = 0.18f; // radius, half thickness

	static void render(LevelRenderContext context, Buddy buddy) {
		Minecraft client = Minecraft.getInstance();
		Config c = CheeseBuddy.config;
		if (!c.enabled || buddy.pos == null || client.level == null || client.player == null
				|| client.player.isSpectator() || client.player.isInvisible()) return;

		float t = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 p = buddy.lastPos.lerp(buddy.pos, t);
		Vec3 camera = context.levelState().cameraRenderState.pos;
		int light = LightCoordsUtil.getLightCoords(client.level, BlockPos.containing(p.x, p.y + 0.5, p.z));
		boolean floating = c.mode.equals("float");

		Identifier texture = Identifier.fromNamespaceAndPath("cheesebuddy",
				"textures/" + c.type.name().toLowerCase(Locale.ROOT) + ".png");
		PoseStack stack = context.poseStack();
		stack.pushPose();
		stack.translate(p.x - camera.x, p.y - camera.y, p.z - camera.z);
		if (floating) stack.translate(0, Mth.sin((buddy.age + t) * 0.1f) * 0.1f, 0);
		stack.mulPose(Axis.YP.rotation(Mth.lerp(t, buddy.lastYaw, buddy.yaw)));
		stack.scale(c.size, c.size, c.size);
		stack.translate(0, R, 0);

		boolean eyes = c.eyes, wedge = c.wedge;
		stack.pushPose();
		// Floating: lay the wheel flat like it is on a cheese board.
		if (floating) stack.mulPose(Axis.ZP.rotationDegrees(90));
		// Only the wheel spins; the eyes stay upright.
		else stack.mulPose(Axis.XP.rotation(Mth.lerp(t, buddy.lastRoll, buddy.roll)));
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(texture),
				(pose, buffer) -> wheel(pose, buffer, light, wedge));
		stack.popPose();

		if (eyes) {
			context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(texture),
					(pose, buffer) -> eyes(pose, buffer, light, floating));
		}
		stack.popPose();
	}

	private static void wheel(PoseStack.Pose pose, VertexConsumer buffer, int light, boolean wedge) {
		int first = wedge ? 3 : 0; // skip 3 segments for the missing slice
		for (int i = first; i < SEGMENTS; i++) {
			float a = angle(i), b = angle(i + 1);
			float y1 = Mth.cos(a) * R, z1 = Mth.sin(a) * R, y2 = Mth.cos(b) * R, z2 = Mth.sin(b) * R;
			for (float x : new float[] {-W, W}) {
				Vertex centre = new Vertex(x, 0, 0, 0.25f, 0.5f);
				Vertex one = new Vertex(x, y1, z1, 0.25f + z1 * 0.5f, 0.5f - y1);
				Vertex two = new Vertex(x, y2, z2, 0.25f + z2 * 0.5f, 0.5f - y2);
				quad(pose, buffer, light, new Vector3f(Math.signum(x), 0, 0), centre, one, two, two);
			}
			float u1 = 0.5f + (i % 5) * 0.1f, u2 = u1 + 0.1f;
			quad(pose, buffer, light, new Vector3f(0, Mth.cos((a + b) / 2), Mth.sin((a + b) / 2)),
					new Vertex(-W, y1, z1, u1, 0), new Vertex(W, y1, z1, u1, 0.5f),
					new Vertex(W, y2, z2, u2, 0.5f), new Vertex(-W, y2, z2, u2, 0));
		}
		if (wedge) {
			cut(pose, buffer, light, angle(first), -1);
			cut(pose, buffer, light, angle(SEGMENTS), 1);
		}
	}

	private static float angle(int i) {
		return i * Mth.TWO_PI / SEGMENTS;
	}

	private static void cut(PoseStack.Pose pose, VertexConsumer buffer, int light, float a, int direction) {
		float y = Mth.cos(a) * R, z = Mth.sin(a) * R;
		Vector3f normal = new Vector3f(0, -Mth.sin(a) * direction, Mth.cos(a) * direction);
		quad(pose, buffer, light, normal,
				new Vertex(-W, 0, 0, 0.5f, 0.5f), new Vertex(W, 0, 0, 0.75f, 0.5f),
				new Vertex(W, y, z, 0.75f, 1), new Vertex(-W, y, z, 0.5f, 1));
	}

	private static void eyes(PoseStack.Pose pose, VertexConsumer buffer, int light, boolean floating) {
		float front = R + 0.005f; // just ahead of the rim
		for (float x : new float[] {-0.09f, 0.09f}) {
			square(pose, buffer, light, x, floating ? 0 : 0.1f, front + 0.01f, 0.065f, 0.8f); // white
			square(pose, buffer, light, x, floating ? 0 : 0.1f, front + 0.02f, 0.03f, 0.9f);  // pupil
		}
	}

	/** A small forward-facing square filled with one colour from the texture. */
	private static void square(PoseStack.Pose pose, VertexConsumer buffer, int light, float x, float y, float z, float s, float u) {
		quad(pose, buffer, light, new Vector3f(0, 0, 1),
				new Vertex(x - s, y - s, z, u, 0.75f), new Vertex(x + s, y - s, z, u, 0.75f),
				new Vertex(x + s, y + s, z, u, 0.75f), new Vertex(x - s, y + s, z, u, 0.75f));
	}

	private record Vertex(float x, float y, float z, float u, float v) {}

	/** Emits a quad wound to face along the normal. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int light, Vector3f n, Vertex a, Vertex b, Vertex c, Vertex d) {
		Vector3f ab = new Vector3f(b.x - a.x, b.y - a.y, b.z - a.z);
		Vector3f ac = new Vector3f(c.x - a.x, c.y - a.y, c.z - a.z);
		Vertex[] order = ab.cross(ac).dot(n) >= 0 ? new Vertex[] {a, b, c, d} : new Vertex[] {d, c, b, a};
		for (Vertex v : order) {
			buffer.addVertex(pose, v.x, v.y, v.z).setColor(-1).setUv(v.u, v.v)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
		}
	}
}
