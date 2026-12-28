package fr.spacedeco.neon;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.grid.ShipBlockEntityHost;
import fr.spacedeco.SpaceDeco;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Les textes des enseignes d'un vaisseau : tous à qui commence à le voir, puis seulement ceux qui changent. */
public record SignTexts(int ship, List<Sign> signs) implements CustomPacketPayload {
	public record Sign(BlockPos pos, SignWords words) {
		private static final StreamCodec<RegistryFriendlyByteBuf, Sign> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Sign::pos,
			SignWords.CODEC, Sign::words, Sign::new);
	}

	public static final Type<SignTexts> TYPE = new Type<>(SpaceDeco.id("sign_texts"));
	/** Enseignes au plus par message. */
	private static final int MOST = 256;
	private static final StreamCodec<RegistryFriendlyByteBuf, SignTexts> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SignTexts::ship,
		Sign.CODEC.apply(ByteBufCodecs.list(MOST)), SignTexts::signs, SignTexts::new);

	@Override
	public Type<SignTexts> type() {
		return TYPE;
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
		EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
			if (entity instanceof ShipEntity ship && ServerPlayNetworking.canSend(player, TYPE)) {
				welcome(ship, player);
			}
		});
	}

	private static void welcome(ShipEntity ship, ServerPlayer player) {
		ShipBlockEntityHost host = ship.blockEntityHost();
		if (host == null) {
			return;
		}
		List<Sign> signs = new ArrayList<>();
		for (SEBlockEntity block : host.blockEntities()) {
			if (block instanceof SignBlockEntity sign && !sign.words().equals(SignWords.NEW)) {
				signs.add(new Sign(sign.gridPos(), sign.words()));
			}
		}
		for (int from = 0; from < signs.size(); from += MOST) {
			ServerPlayNetworking.send(player, new SignTexts(ship.getId(), List.copyOf(signs.subList(from, Math.min(signs.size(), from + MOST)))));
		}
	}

	static void tell(Entity ship, SignBlockEntity sign) {
		SignTexts message = null;
		for (ServerPlayer player : PlayerLookup.tracking(ship)) {
			if (ServerPlayNetworking.canSend(player, TYPE)) {
				message = message == null ? new SignTexts(ship.getId(), List.of(new Sign(sign.gridPos(), sign.words()))) : message;
				ServerPlayNetworking.send(player, message);
			}
		}
	}
}
