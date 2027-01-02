package dev.cheesebuddy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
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

/** The swim ring, the propeller hat and the pretend blocks. */
class Props {
	// A plain white pixel on the cheese sheet, so vertex colour gives a solid colour.
	private static final float U = 52 / 64f, V = 24 / 48f;

	static void blocks(LevelRenderContext context, List<Activity.Block> blocks, Vec3 camera) {
		for (Activity.Block block : blocks) {
			Vec3 min = block.min();
			float w = block.width(), h = block.height();
			int light = LightCoordsUtil.getLightCoords(Minecraft.getInstance().level,
					BlockPos.containing(min.x + w / 2, min.y + h / 2 + 0.01, min.z + w / 2));
			Identifier texture = Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + block.texture() + ".png");
			PoseStack stack = context.poseStack();
			stack.pushPose();
			stack.translate(min.x - camera.x, min.y - camera.y, min.z - camera.z);
			context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(texture),
					(matrix, buffer) -> box(matrix, buffer, light, 0, 0, 0, w, h, w, -1, 0, 0, 1, 1));
			stack.popPose();
		}
	}

	/** A single block with its lowest corner at the stack's origin. */
	static void cube(LevelRenderContext context, PoseStack stack, String name, int light, float size) {
		Identifier texture = Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + name + ".png");
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(texture),
				(matrix, buffer) -> box(matrix, buffer, light, 0, 0, 0, size, size, size, -1, 0, 0, 1, 1));
	}

	/** A red and white life ring. The stack is at the buddy's waist. */
	static void ring(LevelRenderContext context, PoseStack stack, Identifier white, int light, float radius) {
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(white), (matrix, buffer) -> {
			int around = 24, round = 8;
			float tube = radius * 0.3f;
			for (int i = 0; i < around; i++) {
				int colour = (i / 3) % 2 == 0 ? 0xFFE03A30 : 0xFFF8F8F8;
				for (int j = 0; j < round; j++) {
					float a = Mth.TWO_PI * i / around, a2 = Mth.TWO_PI * (i + 1) / around;
					float b = Mth.TWO_PI * j / round, b2 = Mth.TWO_PI * (j + 1) / round;
					Vector3f p = torus(a, b, radius, tube), q = torus(a2, b, radius, tube);
					Vector3f r = torus(a2, b2, radius, tube), s = torus(a, b2, radius, tube);
					Vector3f middle = torus((a + a2) / 2, 0, radius, 0);
					Vector3f n = new Vector3f(p).add(q).add(r).add(s).mul(0.25f).sub(middle).normalize();
					face(matrix, buffer, light, colour, n, p, q, r, s, U, V, U, V);
				}
			}
		});
	}

	private static Vector3f torus(float a, float b, float radius, float tube) {
		float out = radius + tube * Mth.cos(b);
		return new Vector3f(Mth.sin(a) * out, tube * Mth.sin(b), Mth.cos(a) * out);
	}

	/**
	 * Hood, back spikes and a swaying tail. The stack is at the buddy's feet, facing +Z.
	 * Everything scales with grow, so it sprouts and later shrinks away. Sizes are in buddy units.
	 */
	static void godzilla(LevelRenderContext context, PoseStack stack, Identifier white, int light,
			float grow, float top, float back, float headDepth, float time) {
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(white), (matrix, buffer) -> {
			int green = 0xFF3F7D3A, pale = 0xFFB8E070;
			// Spikes from the top of the head down the back.
			for (int i = 0; i < 6; i++) {
				float y = top - i * top * 0.13f;
				float z = i < 3 ? -headDepth : -back;
				float high = (0.17f - Math.abs(i - 2) * 0.022f) * grow;
				box(matrix, buffer, light, -0.03f, y - high / 2, z - high * 0.6f, 0.03f, y + high / 2, z, pale, U, V, U, V);
				box(matrix, buffer, light, -0.02f, y - high / 4, z - high, 0.02f, y + high / 4, z - high * 0.6f, pale, U, V, U, V);
			}
			// Tail, thinner and lower towards the tip.
			for (int i = 0; i < 6; i++) {
				float thick = (0.13f - i * 0.017f) * grow;
				float x = Mth.sin(time * 0.2f - i * 0.6f) * 0.03f * i;
				float y = Math.max(thick, top * 0.24f - i * top * 0.04f);
				float z = -back - i * 0.12f * grow;
				box(matrix, buffer, light, x - thick, y - thick, z - 0.12f * grow, x + thick, y + thick, z, green, U, V, U, V);
				if (i % 2 == 0) box(matrix, buffer, light, x - 0.02f, y + thick, z - 0.09f * grow, x + 0.02f, y + thick + 0.07f * grow, z - 0.03f * grow, pale, U, V, U, V);
			}
		});
	}

	/** A cone of little flames, only for show. The stack is at the mouth, facing +Z. */
	static void fire(LevelRenderContext context, PoseStack stack, Identifier white, float time) {
		int bright = 0xF000F0;
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(white), (matrix, buffer) -> {
			for (int i = 0; i < 40; i++) {
				float age = (time * 0.09f + i * 0.618f) % 1;
				float spread = age * 0.35f;
				float x = Mth.sin(i * 12.9f + time * 0.3f) * spread, y = Mth.cos(i * 7.3f + time * 0.4f) * spread * 0.7f;
				float z = age * 1.8f, half = 0.03f + age * 0.08f;
				int colour = age < 0.25f ? 0xFFFFF0A0 : age < 0.6f ? 0xFFFF9A20 : 0xFFE0401C;
				box(matrix, buffer, bright, x - half, y - half, z - half, x + half, y + half, z + half, colour, U, V, U, V);
			}
		});
	}

	/** Cap with spinning blades. The stack is at the top of the buddy's head. */
	static void hat(LevelRenderContext context, PoseStack stack, Identifier white, int light, float head, float time) {
		stack.pushPose();
		stack.scale(head, head, head);
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(white), (matrix, buffer) -> {
			box(matrix, buffer, light, -0.4f, -0.04f, -0.4f, 0.4f, 0.14f, 0.4f, 0xFFE03A30, U, V, U, V);
			box(matrix, buffer, light, -0.25f, 0.14f, -0.25f, 0.25f, 0.24f, 0.25f, 0xFF3A6FE0, U, V, U, V);
			box(matrix, buffer, light, -0.03f, 0.24f, -0.03f, 0.03f, 0.42f, 0.03f, 0xFF404040, U, V, U, V);
		});
		stack.translate(0, 0.42f, 0);
		stack.mulPose(Axis.YP.rotation(time * 1.3f));
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(white), (matrix, buffer) -> {
			box(matrix, buffer, light, -0.55f, 0, -0.08f, -0.02f, 0.03f, 0.08f, 0xFFFFD020, U, V, U, V);
			box(matrix, buffer, light, 0.02f, 0, -0.08f, 0.55f, 0.03f, 0.08f, 0xFF30C050, U, V, U, V);
		});
		stack.popPose();
	}

	private static void box(PoseStack.Pose pose, VertexConsumer buffer, int light, float x0, float y0, float z0,
			float x1, float y1, float z1, int colour, float u0, float v0, float u1, float v1) {
		Vector3f a = new Vector3f(x0, y0, z0), b = new Vector3f(x1, y0, z0), c = new Vector3f(x1, y0, z1), d = new Vector3f(x0, y0, z1);
		Vector3f e = new Vector3f(x0, y1, z0), f = new Vector3f(x1, y1, z0), g = new Vector3f(x1, y1, z1), h = new Vector3f(x0, y1, z1);
		face(pose, buffer, light, colour, new Vector3f(0, -1, 0), a, b, c, d, u0, v0, u1, v1);
		face(pose, buffer, light, colour, new Vector3f(0, 1, 0), h, g, f, e, u0, v0, u1, v1);
		face(pose, buffer, light, colour, new Vector3f(0, 0, -1), e, f, b, a, u0, v0, u1, v1);
		face(pose, buffer, light, colour, new Vector3f(0, 0, 1), g, h, d, c, u0, v0, u1, v1);
		face(pose, buffer, light, colour, new Vector3f(-1, 0, 0), h, e, a, d, u0, v0, u1, v1);
		face(pose, buffer, light, colour, new Vector3f(1, 0, 0), f, g, c, b, u0, v0, u1, v1);
	}

	/** Corners go top left, top right, bottom right, bottom left. Wound to face along n. */
	private static void face(PoseStack.Pose pose, VertexConsumer buffer, int light, int colour, Vector3f n,
			Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1) {
		Vector3f[] corners = {a, b, c, d};
		float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
		boolean keep = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).dot(n) >= 0;
		for (int i = 0; i < 4; i++) {
			int k = keep ? i : 3 - i;
			buffer.addVertex(pose, corners[k].x, corners[k].y, corners[k].z).setColor(colour).setUv(uv[k][0], uv[k][1])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light);
			buffer.setNormal(pose, n.x, n.y, n.z);
		}
	}
}
