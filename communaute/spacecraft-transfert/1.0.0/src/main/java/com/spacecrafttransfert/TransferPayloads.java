// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert;

import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Ce qu'échangent le serveur et l'écran de {@link TransferMenu}. */
public final class TransferPayloads {
	static final int ROWS = 256;

	private TransferPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
	}

	/**
	 * Un vaisseau du joueur. {@code distance} : en blocs, -1 dans un autre monde. {@code refusal} : ce qui empêche de le céder, vide sinon.
	 * {@code offer} : numéro de la proposition en cours, 0 sinon, et {@code to} à qui.
	 */
	public record Ship(UUID id, Component name, int blocks, int distance, Component refusal, int offer, String to) {
		static final StreamCodec<RegistryFriendlyByteBuf, Ship> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Ship::id,
			ComponentSerialization.TRUSTED_STREAM_CODEC, Ship::name, ByteBufCodecs.INT, Ship::blocks, ByteBufCodecs.INT, Ship::distance,
			ComponentSerialization.TRUSTED_STREAM_CODEC, Ship::refusal, ByteBufCodecs.VAR_INT, Ship::offer, ByteBufCodecs.stringUtf8(64), Ship::to, Ship::new);
	}

	/** Une proposition reçue. */
	public record Received(int id, Component name, int blocks, String from, int seconds) {
		static final StreamCodec<RegistryFriendlyByteBuf, Received> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Received::id,
			ComponentSerialization.TRUSTED_STREAM_CODEC, Received::name, ByteBufCodecs.VAR_INT, Received::blocks, ByteBufCodecs.stringUtf8(64),
			Received::from, ByteBufCodecs.VAR_INT, Received::seconds, Received::new);
	}

	/** Tout ce que l'écran affiche, puis le résultat de la dernière action. {@code open} : ouvrir l'écran s'il est fermé. */
	public record State(List<Ship> ships, List<Received> received, List<String> players, Component note, boolean good, boolean open)
			implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SpaceCraftTransfert.MOD_ID, "state"));
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(Ship.CODEC.apply(ByteBufCodecs.list(ROWS)), State::ships,
			Received.CODEC.apply(ByteBufCodecs.list(ROWS)), State::received, ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(ROWS)), State::players,
			ComponentSerialization.TRUSTED_STREAM_CODEC, State::note, ByteBufCodecs.BOOL, State::good, ByteBufCodecs.BOOL, State::open, State::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Une demande : {@link TransferMenu.Action}, le vaisseau et le joueur visés, ou le numéro d'une proposition. */
	public record Ask(int action, UUID ship, String player, int offer) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SpaceCraftTransfert.MOD_ID, "ask"));
		static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ask::action, UUIDUtil.STREAM_CODEC,
			Ask::ship, ByteBufCodecs.stringUtf8(64), Ask::player, ByteBufCodecs.VAR_INT, Ask::offer, Ask::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
