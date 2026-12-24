package fr.spaceshield;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class ShieldPayloads {
	/**
	 * L'état d'un générateur. {@code charge} : pour mille ; {@code rate} : ce qu'elle gagne ou perd, en pour mille par minute ;
	 * {@code seconds} : avant de repartir, après une rupture.
	 */
	public record State(int ship, BlockPos pos, int phase, int charge, boolean up, int seconds, int rate) implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(SpaceShield.id("shield_state"));
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, State::ship, BlockPos.STREAM_CODEC, State::pos, ByteBufCodecs.VAR_INT, State::phase,
			ByteBufCodecs.VAR_INT, State::charge, ByteBufCodecs.BOOL, State::up, ByteBufCodecs.VAR_INT, State::seconds, ByteBufCodecs.VAR_INT, State::rate, State::new);

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	/** Les coups d'un tick, dans le repère du vaisseau. {@code burst} : le bouclier vient de céder. */
	public record Hit(int ship, BlockPos pos, int charge, boolean burst, List<Point> points) implements CustomPacketPayload {
		/** {@code force} : la part de la réserve que ce coup a prise. */
		public record Point(float x, float y, float z, float force) {
			/** Sept octets : la place au quart de bloc près, et la force, qui ne compte plus au-delà d'un huitième de la réserve. */
			static final StreamCodec<RegistryFriendlyByteBuf, Point> CODEC = StreamCodec.of((buf, point) -> {
				buf.writeShort(Math.round(point.x * 4));
				buf.writeShort(Math.round(point.y * 4));
				buf.writeShort(Math.round(point.z * 4));
				buf.writeByte(Math.round(Math.min(0.125F, point.force) * 2040));
			}, buf -> new Point(buf.readShort() / 4F, buf.readShort() / 4F, buf.readShort() / 4F, buf.readUnsignedByte() / 2040F));
		}

		public static final Type<Hit> TYPE = new Type<>(SpaceShield.id("shield_hit"));
		static final StreamCodec<RegistryFriendlyByteBuf, Hit> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Hit::ship, BlockPos.STREAM_CODEC, Hit::pos, ByteBufCodecs.VAR_INT, Hit::charge, ByteBufCodecs.BOOL, Hit::burst,
			Point.CODEC.apply(ByteBufCodecs.list(16)), Hit::points, Hit::new);

		@Override
		public Type<Hit> type() {
			return TYPE;
		}
	}

	private ShieldPayloads() {
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Hit.TYPE, Hit.CODEC);
	}
}
