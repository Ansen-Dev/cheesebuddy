package dev.cheesebuddy;

import com.google.gson.Gson;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Shares your buddy with other players through the server plugin, and shows theirs. */
class Sync {
	private static final int STATE = 0, BLOCKS = 1, GONE = 2;
	private static final Gson GSON = new Gson();

	/** Other players' buddies, by player id. */
	static final Map<UUID, Buddy> others = new HashMap<>();
	private static int ticks;
	private static boolean shown;

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(SyncPayload.TYPE, SyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SyncPayload.TYPE, SyncPayload.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) ->
				context.client().execute(() -> receive(payload.data())));
	}

	static void tick(Minecraft client, Buddy mine) {
		if (client.level == null || client.player == null) {
			others.clear();
			shown = false;
			return;
		}
		ticks++;
		// Forget buddies we have not heard from for a few seconds.
		others.values().removeIf(other -> ++other.silent > 60);
		for (Buddy other : others.values()) other.follow();

		Config c = CheeseBuddy.config;
		if (!c.sync) others.clear();
		if (!ClientPlayNetworking.canSend(SyncPayload.TYPE)) return;
		boolean share = c.sync && c.enabled && mine.pos != null
				&& !client.player.isSpectator() && !client.player.isInvisible();
		try {
			if (!share) {
				if (shown) send(GONE, out -> {});
				shown = false;
				return;
			}
			shown = true;
			if (ticks % 2 == 0) send(STATE, out -> writeState(out, mine));
			if (ticks % 20 == 0) send(BLOCKS, out -> writeBlocks(out, mine.blocks));
		} catch (IOException e) {
			System.err.println("[cheesebuddy] Could not share your buddy: " + e);
		}
	}

	private interface Writer {
		void write(DataOutputStream out) throws IOException;
	}

	private static void send(int kind, Writer body) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			out.writeByte(kind);
			body.write(out);
		}
		if (bytes.size() <= 30000) ClientPlayNetworking.send(new SyncPayload(bytes.toByteArray()));
	}

	private static void writeState(DataOutputStream out, Buddy b) throws IOException {
		out.writeUTF(GSON.toJson(CheeseBuddy.config)); // only appearance settings matter to others
		out.writeDouble(b.pos.x);
		out.writeDouble(b.pos.y);
		out.writeDouble(b.pos.z);
		out.writeFloat(b.yaw);
		out.writeFloat(b.roll);
		out.writeFloat(b.moving);
		out.writeFloat(b.stride);
		out.writeBoolean(b.swimming);
		out.writeBoolean(b.falling);
		out.writeBoolean(b.busy);
		out.writeBoolean(b.working);
		out.writeUTF(b.carrying == null ? "" : b.carrying);
		out.writeBoolean(b.site != null);
		if (b.site != null) {
			out.writeDouble(b.site.centre().x);
			out.writeDouble(b.site.centre().y);
			out.writeDouble(b.site.centre().z);
			out.writeFloat(b.site.cell());
			out.writeInt(b.site.built());
		}
	}

	private static void writeBlocks(DataOutputStream out, List<Activity.Block> blocks) throws IOException {
		out.writeShort(Math.min(blocks.size(), 400));
		for (Activity.Block block : blocks.subList(0, Math.min(blocks.size(), 400))) {
			out.writeDouble(block.min().x);
			out.writeDouble(block.min().y);
			out.writeDouble(block.min().z);
			out.writeFloat(block.width());
			out.writeFloat(block.height());
			out.writeUTF(block.texture());
		}
	}

	/** Everything here came from another player, so it is checked before use. */
	private static void receive(byte[] data) {
		if (!CheeseBuddy.config.sync) return;
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
			UUID id = new UUID(in.readLong(), in.readLong());
			int kind = in.readByte();
			if (kind == GONE) {
				others.remove(id);
			} else if (kind == STATE) {
				Config look = GSON.fromJson(in.readUTF(), Config.class);
				if (look == null) return;
				look.clean();
				Vec3 at = new Vec3(finite(in.readDouble()), finite(in.readDouble()), finite(in.readDouble()));
				if (others.size() >= 50 && !others.containsKey(id)) return;
				Buddy b = others.computeIfAbsent(id, Buddy::new);
				b.look = look;
				b.goal = at;
				b.goalYaw = (float) finite(in.readFloat());
				b.goalRoll = (float) finite(in.readFloat());
				b.goalMoving = (float) Math.clamp(finite(in.readFloat()), 0, 1);
				b.goalStride = (float) finite(in.readFloat());
				b.swimming = in.readBoolean();
				b.falling = in.readBoolean();
				b.busy = in.readBoolean();
				b.working = in.readBoolean();
				String held = in.readUTF();
				b.carrying = texture(held) ? held : null;
				b.site = null;
				if (in.readBoolean()) {
					Vec3 centre = new Vec3(finite(in.readDouble()), finite(in.readDouble()), finite(in.readDouble()));
					float cell = (float) Math.clamp(finite(in.readFloat()), 0.05, 0.3);
					int built = in.readInt();
					if (centre.distanceToSqr(at) < 80 * 80) b.site = new Warehouse.Site(centre, cell, built);
				}
				b.silent = 0;
			} else if (kind == BLOCKS) {
				Buddy b = others.get(id);
				if (b == null) return;
				int count = Math.min(in.readShort(), 400);
				List<Activity.Block> blocks = new ArrayList<>();
				for (int i = 0; i < count; i++) {
					Vec3 min = new Vec3(finite(in.readDouble()), finite(in.readDouble()), finite(in.readDouble()));
					float w = (float) Math.clamp(finite(in.readFloat()), 0.05, 2), h = (float) Math.clamp(finite(in.readFloat()), 0.05, 2);
					String name = in.readUTF();
					if (texture(name) && b.goal != null && min.distanceToSqr(b.goal) < 48 * 48) {
						blocks.add(new Activity.Block(min, w, h, name));
					}
				}
				b.blocks = blocks;
			}
		} catch (IOException | RuntimeException e) {
			System.err.println("[cheesebuddy] Ignored a bad buddy packet: " + e);
		}
	}

	private static double finite(double value) {
		if (!Double.isFinite(value)) throw new IllegalArgumentException("not a number");
		return value;
	}

	private static boolean texture(String name) {
		return name.length() < 40 && name.matches("[a-z_]+");
	}
}
