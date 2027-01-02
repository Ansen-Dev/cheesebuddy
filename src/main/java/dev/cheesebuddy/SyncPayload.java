package dev.cheesebuddy;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Raw bytes, so the server plugin needs no Minecraft classes to pass them on. */
record SyncPayload(byte[] data) implements CustomPacketPayload {
	static final CustomPacketPayload.Type<SyncPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("cheesebuddy", "sync"));
	static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.of(
			(buf, payload) -> buf.writeBytes(payload.data),
			buf -> {
				byte[] data = new byte[buf.readableBytes()];
				buf.readBytes(data);
				return new SyncPayload(data);
			});

	@Override
	public CustomPacketPayload.Type<SyncPayload> type() {
		return TYPE;
	}
}
