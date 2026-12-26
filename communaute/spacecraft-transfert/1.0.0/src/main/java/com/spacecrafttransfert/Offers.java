// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert;

import com.spacecraft.core.RateLimiter;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.limit.ShipLimits;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Les propositions en cours. Un vaisseau ne change de main que si son propriétaire le propose et que l'autre joueur accepte ; tout est
 * revérifié au moment d'accepter. Rien n'est enregistré : une proposition tombe au bout de deux minutes, ou si l'un des deux s'en va.
 */
public final class Offers {
	public static final int LIFETIME = 2400;

	public record Offer(int id, UUID ship, Component shipName, int blocks, UUID giver, String giverName, UUID target, String targetName, long end) {
	}

	/** Le résultat d'une action, montré au joueur qui l'a demandée. */
	public record Result(boolean good, Component message) {
		static Result no(Component message) {
			return new Result(false, message);
		}
	}

	private record Pair(UUID giver, UUID target) {
	}

	private static final Map<Integer, Offer> OFFERS = new LinkedHashMap<>();
	/** Trois propositions par minute au plus d'un joueur à un autre : personne ne se fait harceler. */
	private static final RateLimiter PACE = new RateLimiter(RateLimiter.Window.perMinute(3));
	private static int next = 1;

	private Offers() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(Offers::tick);
		ServerPlayerEvents.LEAVE.register(Offers::left);
		// États statiques : sans remise à zéro, ils passeraient d'un monde solo à l'autre.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			OFFERS.clear();
			PACE.clear();
		});
	}

	public static List<Offer> all() {
		return List.copyOf(OFFERS.values());
	}

	public static @Nullable Offer of(UUID ship) {
		return OFFERS.values().stream().filter(offer -> offer.ship().equals(ship)).findFirst().orElse(null);
	}

	public static Result propose(ServerPlayer giver, @Nullable ShipEntity pointed, ServerPlayer target) {
		MinecraftServer server = giver.level().getServer();
		if (pointed == null) {
			return Result.no(Texts.of("refused.no_ship"));
		}
		if (target == giver) {
			return Result.no(Texts.of("refused.self"));
		}
		Ships.Whole whole = Ships.whole(server, pointed, giver.getUUID());
		if (whole.refusal() != null) {
			return Result.no(whole.refusal());
		}
		ShipEntity ship = whole.root();
		if (of(ship.getUUID()) != null) {
			return Result.no(Texts.of("refused.already"));
		}
		if (ShipLimits.refusalFor(server, target.getUUID(), ShipLimits.Reason.ASSEMBLE) != null) {
			return Result.no(Texts.of("refused.their_limit", target.getScoreboardName()));
		}
		if (!PACE.tryAcquire(new Pair(giver.getUUID(), target.getUUID()), server.getTickCount())) {
			return Result.no(Texts.of("refused.too_fast", target.getScoreboardName()));
		}
		Component name = Ships.name(Ships.customName(ship), whole.blocks());
		Offer offer = new Offer(next++, ship.getUUID(), name, whole.blocks(), giver.getUUID(), giver.getScoreboardName(), target.getUUID(),
			target.getScoreboardName(), server.getTickCount() + LIFETIME);
		OFFERS.put(offer.id(), offer);
		target.sendSystemMessage(Texts.of("offer.received", offer.giverName(), name, offer.blocks()).withStyle(ChatFormatting.YELLOW)
			.append(" ").append(button("accept", "accepter", offer, ChatFormatting.GREEN))
			.append(" ").append(button("decline", "refuser", offer, ChatFormatting.RED)));
		return new Result(true, Texts.of("offer.sent", name, offer.targetName()));
	}

	/** Le bouton de chat qui lance {@code /transfert <verb> <numéro>}. */
	static MutableComponent button(String key, String verb, Offer offer, ChatFormatting color) {
		return Texts.of("button." + key).withStyle(style -> style.withColor(color).withBold(true)
			.withClickEvent(new ClickEvent.RunCommand("/transfert " + verb + " " + offer.id()))
			.withHoverEvent(new HoverEvent.ShowText(Texts.of("button." + key + ".about", offer.shipName()))));
	}

	public static Result accept(ServerPlayer player, int id) {
		Offer offer = OFFERS.get(id);
		if (offer == null || !offer.target().equals(player.getUUID())) {
			return Result.no(Texts.of("refused.no_offer"));
		}
		MinecraftServer server = player.level().getServer();
		ShipEntity ship = Ships.find(server, offer.ship());
		if (ship == null) {
			OFFERS.remove(id);
			tell(server, offer.giver(), Texts.of("offer.lost", offer.shipName()), false);
			return Result.no(Texts.of("offer.lost", offer.shipName()));
		}
		Ships.Whole whole = Ships.whole(server, ship, offer.giver());
		if (whole.refusal() != null) {
			// L'obstacle peut disparaître (désamarrage) : la proposition reste ouverte jusqu'à son terme.
			tell(server, offer.giver(), Texts.of("offer.blocked", offer.targetName(), offer.shipName(), whole.refusal()), false);
			return Result.no(Texts.of("offer.not_ready", offer.shipName()));
		}
		Component limit = ShipLimits.refusalFor(server, player.getUUID(), ShipLimits.Reason.ASSEMBLE);
		if (limit != null) {
			return Result.no(limit);
		}
		OFFERS.remove(id);
		Ships.give(server, whole, player.getUUID(), player.getScoreboardName());
		SpaceCraftTransfert.LOGGER.info("Vaisseau {} ({}, {} blocs, {} partie(s)) en {} {} : cédé par {} ({}) à {} ({})", whole.root().getUUID(),
			offer.shipName().getString(), whole.blocks(), whole.parts().size(), whole.root().level().dimension().identifier(),
			whole.root().blockPosition().toShortString(), offer.giverName(), offer.giver(), player.getScoreboardName(), player.getUUID());
		tell(server, offer.giver(), Texts.of("done.given", offer.shipName(), offer.targetName()), true);
		return new Result(true, Texts.of("done.received", offer.shipName(), offer.giverName()));
	}

	public static Result decline(ServerPlayer player, int id) {
		Offer offer = OFFERS.get(id);
		if (offer == null || !offer.target().equals(player.getUUID())) {
			return Result.no(Texts.of("refused.no_offer"));
		}
		OFFERS.remove(id);
		tell(player.level().getServer(), offer.giver(), Texts.of("offer.declined", offer.targetName(), offer.shipName()), false);
		return new Result(true, Texts.of("offer.you_declined", offer.shipName()));
	}

	public static Result cancel(ServerPlayer player, int id) {
		Offer offer = OFFERS.get(id);
		if (offer == null || !offer.giver().equals(player.getUUID())) {
			return Result.no(Texts.of("refused.no_offer"));
		}
		OFFERS.remove(id);
		tell(player.level().getServer(), offer.target(), Texts.of("offer.cancelled", offer.giverName(), offer.shipName()), false);
		return new Result(true, Texts.of("offer.you_cancelled", offer.shipName()));
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		if (server.getTickCount() % 1200 == 0) {
			PACE.purgeExpired(server.getTickCount());
		}
		for (Offer offer : all()) {
			if (server.getTickCount() >= offer.end()) {
				OFFERS.remove(offer.id());
				Component message = Texts.of("offer.expired", offer.shipName());
				tell(server, offer.giver(), message, false);
				tell(server, offer.target(), message, false);
			}
		}
	}

	private static void left(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		for (Offer offer : all()) {
			boolean giver = offer.giver().equals(player.getUUID());
			if (giver || offer.target().equals(player.getUUID())) {
				OFFERS.remove(offer.id());
				tell(server, giver ? offer.target() : offer.giver(), Texts.of("offer.left", player.getScoreboardName(), offer.shipName()), false);
			}
		}
	}

	private static void tell(MinecraftServer server, UUID id, Component message, boolean good) {
		ServerPlayer player = server.getPlayerList().getPlayer(id);
		if (player != null) {
			player.sendSystemMessage(message.copy().withStyle(good ? ChatFormatting.GREEN : ChatFormatting.GRAY));
		}
	}
}
