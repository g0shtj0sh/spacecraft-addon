package fr.spaceradar;

import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RadarPayloads {
	private static final int MAX_NAME = 32;

	/**
	 * Une grille trouvée. {@code place} et {@code speed} (blocs par seconde) : dans le monde du radar. {@code size} : de 0, petite, à 3,
	 * immense. {@code name} : seulement pour une grille alliée. Un filon a son minerai dans {@code ore} (numéro du bloc, sinon -1) et son nombre
	 * de {@code blocks}.
	 */
	public record Contact(long id, Optional<UUID> ship, boolean ally, boolean powered, int size, Vec3 place, Vec3 speed, String name,
		int ore, int blocks) {
		public boolean vein() {
			return ore >= 0;
		}

		static final StreamCodec<ByteBuf, Contact> CODEC = StreamCodec.of((buf, contact) -> {
			buf.writeLong(contact.id);
			buf.writeByte((contact.ship.isPresent() ? 1 : 0) | (contact.ally ? 2 : 0) | (contact.powered ? 4 : 0) | contact.size << 3 | (contact.vein() ? 32 : 0));
			contact.ship.ifPresent(ship -> UUIDUtil.STREAM_CODEC.encode(buf, ship));
			Vec3.STREAM_CODEC.encode(buf, contact.place);
			if (contact.vein()) {
				ByteBufCodecs.VAR_INT.encode(buf, contact.ore);
				ByteBufCodecs.VAR_INT.encode(buf, contact.blocks);
				return;
			}
			buf.writeFloat((float) contact.speed.x);
			buf.writeFloat((float) contact.speed.y);
			buf.writeFloat((float) contact.speed.z);
			ByteBufCodecs.stringUtf8(MAX_NAME).encode(buf, contact.name);
		}, buf -> {
			long id = buf.readLong();
			int bits = buf.readByte();
			Optional<UUID> ship = (bits & 1) != 0 ? Optional.of(UUIDUtil.STREAM_CODEC.decode(buf)) : Optional.empty();
			Vec3 place = Vec3.STREAM_CODEC.decode(buf);
			if ((bits & 32) != 0) {
				return new Contact(id, ship, false, false, bits >> 3 & 3, place, Vec3.ZERO, "", ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf));
			}
			Vec3 speed = new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
			return new Contact(id, ship, (bits & 2) != 0, (bits & 4) != 0, bits >> 3 & 3, place, speed, ByteBufCodecs.stringUtf8(MAX_NAME).decode(buf), -1, 0);
		});

		static String clip(String name) {
			return name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name;
		}
	}

	/** Un tour de parabole. {@code radar} : voir {@link #key} ; {@code cockpit} : à montrer aussi dans le cockpit ; {@code on} : le radar tourne. */
	public record Sweep(long radar, boolean on, boolean cockpit, int range, int speed, Vec3 origin, List<Contact> contacts) implements CustomPacketPayload {
		public static final Type<Sweep> TYPE = new Type<>(SpaceRadar.id("sweep"));
		static final StreamCodec<RegistryFriendlyByteBuf, Sweep> CODEC = StreamCodec.composite(
			ByteBufCodecs.LONG, Sweep::radar, ByteBufCodecs.BOOL, Sweep::on, ByteBufCodecs.BOOL, Sweep::cockpit, ByteBufCodecs.VAR_INT, Sweep::range, ByteBufCodecs.VAR_INT, Sweep::speed,
			Vec3.STREAM_CODEC, Sweep::origin, Contact.CODEC.apply(ByteBufCodecs.list(OreScan.MAX_VEINS)), Sweep::contacts, Sweep::new);

		@Override
		public Type<Sweep> type() {
			return TYPE;
		}
	}

	/** La vitesse d'une parabole, en tours par minute : pour ceux qui la voient tourner sans regarder son écran. */
	public record Pace(long radar, int speed) implements CustomPacketPayload {
		public static final Type<Pace> TYPE = new Type<>(SpaceRadar.id("pace"));
		static final StreamCodec<RegistryFriendlyByteBuf, Pace> CODEC = StreamCodec.composite(ByteBufCodecs.LONG, Pace::radar, ByteBufCodecs.VAR_INT, Pace::speed, Pace::new);
		private static final double SEEN = 160;

		static void tell(ServerLevel level, Vec3 from, long radar, int speed) {
			for (ServerPlayer player : level.players()) {
				if (player.distanceToSqr(from) < SEEN * SEEN && ServerPlayNetworking.canSend(player, TYPE)) {
					ServerPlayNetworking.send(player, new Pace(radar, speed));
				}
			}
		}

		@Override
		public Type<Pace> type() {
			return TYPE;
		}
	}

	private RadarPayloads() {
	}

	/** Le numéro d'un radar : son vaisseau, s'il est à bord, et sa case. */
	public static long key(@Nullable UUID ship, BlockPos pos) {
		long key = pos.asLong() * 0x9E3779B97F4A7C15L;
		return ship == null ? key : key ^ ship.getMostSignificantBits() * 31 + ship.getLeastSignificantBits();
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Sweep.TYPE, Sweep.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Pace.TYPE, Pace.CODEC);
	}
}
