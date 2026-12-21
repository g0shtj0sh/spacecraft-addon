package fr.spacecraftsuit;

import com.spacecraft.survival.SuitRuntime;
import com.spacecraft.survival.SuitService;
import com.spacecraft.survival.SuitState;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpaceCraftSuit implements ModInitializer {
	public static final String MOD_ID = "spacecraft_suit";
	public static final Logger LOGGER = LoggerFactory.getLogger("spacecraft_suit");

	/** L'apparence, sauvegardée avec le joueur et envoyée à tous ceux qui le voient. */
	public static final AttachmentType<SuitLook> LOOK = AttachmentRegistry.create(id("look"),
		b -> b.persistent(SuitLook.CODEC).copyOnDeath().syncWith(SuitLook.STREAM_CODEC, AttachmentSyncPredicate.all()));
	/** SpaceCraft n'envoie l'état de la combinaison qu'à son porteur ; les autres en ont besoin pour la voir vivre. */
	public static final AttachmentType<Byte> STATUS = AttachmentRegistry.create(id("status"),
		b -> b.syncWith(ByteBufCodecs.BYTE, AttachmentSyncPredicate.allButTarget()));

	private static final int MAX_CHANGES_PER_SECOND = 10;
	private static final Map<UUID, Integer> CHANGES = new HashMap<>();

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		SuitStands.initialize();
		PayloadTypeRegistry.serverboundPlay().register(SetLookPayload.TYPE, SetLookPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(SetLookPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (CHANGES.merge(player.getUUID(), 1, Integer::sum) <= MAX_CHANGES_PER_SECOND) {
				player.setAttached(LOOK, payload.look());
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(SpaceCraftSuit::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> CHANGES.clear());
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 == 0) {
			CHANGES.clear();
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			SuitRuntime suit = SuitService.existing(player);
			byte status = suit == null ? SuitStatus.CALM.pack() : SuitStatus.of(
				suit.has(SuitState.HELMET_CLOSED),
				suit.oxygenFraction(),
				(suit.status() & SuitState.ASPHYXIA) != 0,
				!suit.has(SuitState.HELMET_CLOSED) && (suit.status() & SuitState.BREATHABLE) != 0,
				SuitService.jetpackEngagedRecently(player, 3),
				SuitService.jetpackUsable(player) && !player.onGround()
			).pack();
			Byte known = player.getAttached(STATUS);
			if (known == null || known != status) {
				player.setAttached(STATUS, status);
			}
		}
	}
}
