package fr.spacecraftsuit;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client vers serveur : « voici ma nouvelle apparence ». */
public record SetLookPayload(SuitLook look) implements CustomPacketPayload {
	public static final Type<SetLookPayload> TYPE = new Type<>(SpaceCraftSuit.id("set_look_v2"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SetLookPayload> CODEC = StreamCodec.of(
		(buf, payload) -> SuitLook.STREAM_CODEC.encode(buf, payload.look),
		buf -> new SetLookPayload(SuitLook.STREAM_CODEC.decode(buf))
	);

	@Override
	public Type<SetLookPayload> type() {
		return TYPE;
	}
}
