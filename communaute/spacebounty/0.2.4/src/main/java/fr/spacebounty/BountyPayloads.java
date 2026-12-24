package fr.spacebounty;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class BountyPayloads {
	private BountyPayloads() {
	}

	/** Une ligne du tableau. mine : 1 = je traque, 2 = j'ai la plaque, 4 = je l'ai posée. Le nom du poseur n'est jamais envoyé. */
	public record Row(UUID id, UUID target, String name, long reward, int hoursLeft, boolean taken, boolean killed, boolean online, int mine) {
		static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.of((b, r) -> {
			b.writeUUID(r.id).writeUUID(r.target);
			b.writeUtf(r.name).writeVarLong(r.reward).writeVarInt(r.hoursLeft);
			b.writeByte((r.taken ? 1 : 0) | (r.killed ? 2 : 0) | (r.online ? 4 : 0) | r.mine << 3);
		}, b -> {
			UUID id = b.readUUID(), target = b.readUUID();
			String name = b.readUtf();
			long reward = b.readVarLong();
			int hours = b.readVarInt(), flags = b.readByte();
			return new Row(id, target, name, reward, hours, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, flags >> 3 & 7);
		});
	}

	/** balance = -1 : argent du serveur illisible. */
	public record Board(boolean open, List<Row> rows, long balance, long minimum, int tax, String currency, String message, boolean good) implements CustomPacketPayload {
		public static final Type<Board> TYPE = new Type<>(SpaceBounty.id("board"));
		static final StreamCodec<RegistryFriendlyByteBuf, List<Row>> ROWS = Row.CODEC.apply(ByteBufCodecs.list(512));
		public static final StreamCodec<RegistryFriendlyByteBuf, Board> CODEC = StreamCodec.of((b, p) -> {
			b.writeBoolean(p.open);
			ROWS.encode(b, p.rows);
			b.writeLong(p.balance).writeLong(p.minimum);
			b.writeVarInt(p.tax).writeUtf(p.currency).writeUtf(p.message).writeBoolean(p.good);
		}, b -> new Board(b.readBoolean(), ROWS.decode(b), b.readLong(), b.readLong(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readBoolean()));

		@Override
		public Type<Board> type() {
			return TYPE;
		}
	}

	/** Une bannière à l'écran : hunted, near, killed, toolate ou refund. detail : un nom ou une somme. */
	public record Notice(String kind, String detail) implements CustomPacketPayload {
		public static final Type<Notice> TYPE = new Type<>(SpaceBounty.id("notice"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Notice> CODEC = StreamCodec.of((b, p) -> b.writeUtf(p.kind).writeUtf(p.detail), b -> new Notice(b.readUtf(), b.readUtf()));

		@Override
		public Type<Notice> type() {
			return TYPE;
		}
	}

	public enum Act { REFRESH, POST, ACCEPT, ABANDON, REDEEM, CANCEL, TRACKER }

	/** subject : l'id de la prime, ou celui du joueur visé pour POST. */
	public record Do(Act act, UUID subject, long amount) implements CustomPacketPayload {
		public static final Type<Do> TYPE = new Type<>(SpaceBounty.id("do"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Do> CODEC = StreamCodec.of((b, p) -> {
			b.writeEnum(p.act);
			UUIDUtil.STREAM_CODEC.encode(b, p.subject);
			b.writeVarLong(p.amount);
		}, b -> new Do(b.readEnum(Act.class), UUIDUtil.STREAM_CODEC.decode(b), b.readVarLong()));

		@Override
		public Type<Do> type() {
			return TYPE;
		}
	}
}
