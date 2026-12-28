package fr.spacetractor;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public final class TractorPayloads {
	/**
	 * Ce que montre un rayon. {@code ship} : le vaisseau qui porte le bloc, -1 dans le monde ; {@code target} : le vaisseau tenu,
	 * -1 sinon ; {@code length} : longueur en demi-blocs, 0 quand le rayon est éteint ; {@code busy} : il tire des objets.
	 */
	public record Beam(int ship, BlockPos pos, int target, int length, boolean busy, boolean push) implements CustomPacketPayload {
		public static final Type<Beam> TYPE = new Type<>(SpaceTractor.id("tractor_beam"));
		static final StreamCodec<RegistryFriendlyByteBuf, Beam> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Beam::ship, BlockPos.STREAM_CODEC, Beam::pos, ByteBufCodecs.VAR_INT, Beam::target,
			ByteBufCodecs.VAR_INT, Beam::length, ByteBufCodecs.BOOL, Beam::busy, ByteBufCodecs.BOOL, Beam::push, Beam::new);

		@Override
		public Type<Beam> type() {
			return TYPE;
		}
	}

	/** Au joueur attrapé, à chaque tick : d'où vient le rayon, vers où, et la vitesse de ce qui le porte, en blocs par tick. */
	public record Held(Vec3 from, Vec3 dir, Vec3 frame, int range, int stop, boolean push) implements CustomPacketPayload {
		public static final Type<Held> TYPE = new Type<>(SpaceTractor.id("tractor_held"));
		static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC = StreamCodec.composite(
			Vec3.STREAM_CODEC, Held::from, Vec3.STREAM_CODEC, Held::dir, Vec3.STREAM_CODEC, Held::frame,
			ByteBufCodecs.VAR_INT, Held::range, ByteBufCodecs.VAR_INT, Held::stop, ByteBufCodecs.BOOL, Held::push, Held::new);

		@Override
		public Type<Held> type() {
			return TYPE;
		}
	}

	private TractorPayloads() {
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Beam.TYPE, Beam.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Held.TYPE, Held.CODEC);
	}
}
