package fr.spacestorage;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** Les échanges entre l'écran du stockage central et le serveur. */
public final class StoragePayloads {
	public static final int TAKE_STACK = 0, TAKE_HALF = 1, TAKE_TO_INVENTORY = 2, PUT_ALL = 3, PUT_ONE = 4;

	/** Une ligne du stock. L'objet n'est envoyé que la première fois, ensuite son numéro suffit. */
	public record Entry(int id, ItemStack stack, long count) {
		static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Entry::id, ItemStack.OPTIONAL_STREAM_CODEC, Entry::stack, ByteBufCodecs.VAR_LONG, Entry::count, Entry::new);
	}

	/** Les lignes qui ont changé. */
	public record Contents(int containerId, List<Entry> entries) implements CustomPacketPayload {
		public static final Type<Contents> TYPE = new Type<>(SpaceStorage.id("storage_contents"));
		static final StreamCodec<RegistryFriendlyByteBuf, Contents> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Contents::containerId, Entry.CODEC.apply(ByteBufCodecs.list(256)), Contents::entries, Contents::new);

		@Override
		public Type<Contents> type() {
			return TYPE;
		}
	}

	/** Conteneurs reliés et remplissage. */
	public record State(int containerId, boolean online, int containers, int used, int slots) implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(SpaceStorage.id("storage_state"));
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, State::containerId, ByteBufCodecs.BOOL, State::online, ByteBufCodecs.VAR_INT, State::containers,
			ByteBufCodecs.VAR_INT, State::used, ByteBufCodecs.VAR_INT, State::slots, State::new);

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	/** Les chiffres affichés sur l'écran du bloc, pour les joueurs proches. {@code ship} : numéro du vaisseau, -1 dans le monde. */
	public record Panel(int ship, BlockPos pos, int containers, int used, int slots, long total) implements CustomPacketPayload {
		public static final Type<Panel> TYPE = new Type<>(SpaceStorage.id("storage_panel"));
		static final StreamCodec<RegistryFriendlyByteBuf, Panel> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Panel::ship, BlockPos.STREAM_CODEC, Panel::pos, ByteBufCodecs.VAR_INT, Panel::containers,
			ByteBufCodecs.VAR_INT, Panel::used, ByteBufCodecs.VAR_INT, Panel::slots, ByteBufCodecs.VAR_LONG, Panel::total, Panel::new);

		@Override
		public Type<Panel> type() {
			return TYPE;
		}
	}

	/** Un clic du joueur dans la grille. */
	public record Action(int containerId, int kind, int id) implements CustomPacketPayload {
		public static final Type<Action> TYPE = new Type<>(SpaceStorage.id("storage_action"));
		static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Action::containerId, ByteBufCodecs.VAR_INT, Action::kind, ByteBufCodecs.VAR_INT, Action::id, Action::new);

		@Override
		public Type<Action> type() {
			return TYPE;
		}
	}

	private StoragePayloads() {
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(Contents.TYPE, Contents.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(State.TYPE, State.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Panel.TYPE, Panel.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Action.TYPE, Action.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Action.TYPE, (action, context) -> {
			if (context.player().containerMenu instanceof StorageMenu menu && menu.containerId == action.containerId()) {
				menu.act(action);
			}
		});
	}
}
