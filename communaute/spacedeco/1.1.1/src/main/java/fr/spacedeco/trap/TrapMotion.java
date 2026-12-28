package fr.spacedeco.trap;

import fr.spacedeco.SpaceDeco;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Une trappe se met à bouger. {@code ship} : le vaisseau qui la porte, -1 dans le monde ; {@code step} : d'où elle part. */
public record TrapMotion(int ship, BlockPos pos, boolean open, int step) implements CustomPacketPayload {
	public static final Type<TrapMotion> TYPE = new Type<>(SpaceDeco.id("trap_motion"));
	static final StreamCodec<RegistryFriendlyByteBuf, TrapMotion> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, TrapMotion::ship,
		BlockPos.STREAM_CODEC, TrapMotion::pos, ByteBufCodecs.BOOL, TrapMotion::open, ByteBufCodecs.VAR_INT, TrapMotion::step, TrapMotion::new);

	@Override
	public Type<TrapMotion> type() {
		return TYPE;
	}
}
