package dev.cheesebuddy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** The Amazon warehouse as a 1:3 model, drawn one small cube per 3x3x3 blocks of the schematic. */
class Warehouse {
	/** Where a model stands (centre of its floor), its cube size and how many cubes are placed. */
	record Site(Vec3 centre, float cell, int built) {}

	private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
	private static final float[][][] CORNERS = {
			{{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}, {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
			{{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}}, {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
			{{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}}, {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}}};
	private static final float[][] UV = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};

	private static Warehouse model;

	final int wide, high, deep, size;
	private final String[] textures;
	private final int[][] cells;      // x, y, z, texture; in building order (bottom up)
	private final int[][] neighbours; // cube on each side, or -1
	private final int[][] byTexture;  // cube numbers per texture, ascending

	static Warehouse get() {
		if (model == null) {
			try (InputStream raw = Warehouse.class.getResourceAsStream("/assets/cheesebuddy/builds/amazon.bin")) {
				model = new Warehouse(new DataInputStream(new GZIPInputStream(raw)));
			} catch (IOException e) {
				throw new IllegalStateException("Could not read the warehouse model", e);
			}
		}
		return model;
	}

	private Warehouse(DataInputStream in) throws IOException {
		textures = new String[in.readUnsignedByte()];
		for (int i = 0; i < textures.length; i++) textures[i] = in.readUTF();
		wide = in.readUnsignedShort();
		high = in.readUnsignedShort();
		deep = in.readUnsignedShort();
		size = in.readInt();
		cells = new int[size][4];
		Map<Integer, Integer> at = new HashMap<>();
		int[] counts = new int[textures.length];
		for (int i = 0; i < size; i++) {
			for (int k = 0; k < 4; k++) cells[i][k] = in.readUnsignedByte();
			at.put(key(cells[i][0], cells[i][1], cells[i][2]), i);
			counts[cells[i][3]]++;
		}
		neighbours = new int[size][6];
		byTexture = new int[textures.length][];
		for (int t = 0; t < textures.length; t++) byTexture[t] = new int[counts[t]];
		int[] next = new int[textures.length];
		for (int i = 0; i < size; i++) {
			int[] c = cells[i];
			for (int s = 0; s < 6; s++) {
				neighbours[i][s] = at.getOrDefault(key(c[0] + SIDES[s][0], c[1] + SIDES[s][1], c[2] + SIDES[s][2]), -1);
			}
			byTexture[c[3]][next[c[3]]++] = i;
		}
	}

	private static int key(int x, int y, int z) {
		return (x + 1) * 1_000_000 + (y + 1) * 1000 + z + 1;
	}

	String texture(int cube) {
		return textures[cells[cube][3]];
	}

	/** Middle of a cube, measured from the centre of the floor, in cubes. */
	Vec3 offset(int cube) {
		return new Vec3(cells[cube][0] + 0.5 - wide / 2.0, cells[cube][1], cells[cube][2] + 0.5 - deep / 2.0);
	}

	static void render(LevelRenderContext context, Site site, Vec3 camera) {
		Warehouse w = get();
		float cell = site.cell();
		int built = Math.min(site.built(), w.size);
		if (built <= 0) return;
		int light = LightCoordsUtil.getLightCoords(Minecraft.getInstance().level,
				BlockPos.containing(site.centre().x, site.centre().y + w.high * cell + 0.5, site.centre().z));
		PoseStack stack = context.poseStack();
		stack.pushPose();
		stack.translate(site.centre().x - camera.x - w.wide * cell / 2,
				site.centre().y - camera.y + 0.002, site.centre().z - camera.z - w.deep * cell / 2);
		for (int t = 0; t < w.textures.length; t++) {
			int[] list = w.byTexture[t];
			if (list.length == 0 || list[0] >= built) continue;
			Identifier texture = Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + w.textures[t] + ".png");
			context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityCutout(texture),
					(matrix, buffer) -> w.draw(matrix, buffer, light, cell, list, built));
		}
		stack.popPose();
	}

	private void draw(PoseStack.Pose pose, VertexConsumer buffer, int light, float cell, int[] list, int built) {
		int end = Arrays.binarySearch(list, built);
		end = end < 0 ? -end - 1 : end;
		for (int n = 0; n < end; n++) {
			int i = list[n];
			int[] c = cells[i];
			for (int s = 0; s < 6; s++) {
				// Skip faces that are buried, and the underside on the ground.
				if (neighbours[i][s] >= 0 && neighbours[i][s] < built || s == 3 && c[1] == 0) continue;
				for (int v = 0; v < 4; v++) {
					float[] corner = CORNERS[s][v];
					buffer.addVertex(pose, (c[0] + corner[0]) * cell, (c[1] + corner[1]) * cell, (c[2] + corner[2]) * cell)
							.setColor(-1).setUv(UV[v][0], UV[v][1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light);
					buffer.setNormal(pose, SIDES[s][0], SIDES[s][1], SIDES[s][2]);
				}
			}
		}
	}
}
