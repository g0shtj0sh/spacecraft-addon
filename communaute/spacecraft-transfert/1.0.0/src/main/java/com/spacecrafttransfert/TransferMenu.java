// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.spacecraft.core.RateLimiter;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipRegistry;
import com.spacecraft.ship.limit.ShipLimits;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * La commande {@code /transfert}. Seule, elle ouvre un écran (client/TransferScreen) ; un joueur qui n'a pas l'addon passe par ses
 * sous-commandes et les boutons du chat. L'écran ne décide de rien : chaque demande est vérifiée par {@link Offers}.
 */
public final class TransferMenu {
	/** Ce que l'écran peut demander. L'ordre fait partie du protocole. */
	public enum Action {
		REFRESH, PROPOSE, CANCEL, ACCEPT, DECLINE
	}

	private static final RateLimiter ASKS = new RateLimiter(RateLimiter.Window.perSecond(8));

	private TransferMenu() {
	}

	static void init() {
		ServerPlayNetworking.registerGlobalReceiver(TransferPayloads.Ask.TYPE, (ask, context) -> answer(context.player(), ask));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ASKS.clear());
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("transfert").executes(ctx -> open(ctx.getSource().getPlayerOrException()))
			.then(Commands.literal("donner").then(Commands.argument("joueur", EntityArgument.player()).executes(ctx -> {
				ServerPlayer player = ctx.getSource().getPlayerOrException();
				return report(player, Offers.propose(player, Ships.pointed(player), EntityArgument.getPlayer(ctx, "joueur")), true);
			})))
			.then(reply("accepter", Offers::accept, false))
			.then(reply("refuser", Offers::decline, false))
			.then(reply("annuler", Offers::cancel, true)));
	}

	/** Sans numéro, la réponse vise la proposition la plus récente du joueur. */
	private static LiteralArgumentBuilder<CommandSourceStack> reply(String verb, BiFunction<ServerPlayer, Integer, Offers.Result> action, boolean giver) {
		return Commands.literal(verb).executes(ctx -> {
			ServerPlayer player = ctx.getSource().getPlayerOrException();
			Predicate<Offers.Offer> mine = offer -> (giver ? offer.giver() : offer.target()).equals(player.getUUID());
			return report(player, action.apply(player, Offers.all().stream().filter(mine).mapToInt(Offers.Offer::id).max().orElse(0)), false);
		}).then(Commands.argument("numero", IntegerArgumentType.integer(1)).executes(ctx -> {
			ServerPlayer player = ctx.getSource().getPlayerOrException();
			return report(player, action.apply(player, IntegerArgumentType.getInteger(ctx, "numero")), false);
		}));
	}

	private static int report(ServerPlayer player, Offers.Result result, boolean proposed) {
		MutableComponent message = result.message().copy().withStyle(result.good() ? ChatFormatting.GREEN : ChatFormatting.RED);
		if (proposed && result.good()) {
			message.append(" ").append(Offers.button("cancel", "annuler", Offers.all().getLast(), ChatFormatting.GRAY));
		}
		player.sendSystemMessage(message);
		return result.good() ? 1 : 0;
	}

	private static int open(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, TransferPayloads.State.TYPE)) {
			ServerPlayNetworking.send(player, state(player, Component.empty(), true, true));
		} else {
			player.sendSystemMessage(Texts.of("help"));
		}
		return 1;
	}

	private static void answer(ServerPlayer player, TransferPayloads.Ask ask) {
		MinecraftServer server = player.level().getServer();
		if (ask.action() < 0 || ask.action() >= Action.values().length || !ASKS.tryAcquire(player.getUUID(), server.getTickCount())) {
			return;
		}
		Offers.Result result = switch (Action.values()[ask.action()]) {
			case REFRESH -> new Offers.Result(true, Component.empty());
			case PROPOSE -> {
				ServerPlayer target = server.getPlayerList().getPlayerByName(ask.player());
				yield target == null ? Offers.Result.no(Texts.of("refused.gone", ask.player())) : Offers.propose(player, Ships.find(server, ask.ship()), target);
			}
			case CANCEL -> Offers.cancel(player, ask.offer());
			case ACCEPT -> Offers.accept(player, ask.offer());
			case DECLINE -> Offers.decline(player, ask.offer());
		};
		ServerPlayNetworking.send(player, state(player, result.message(), result.good(), false));
	}

	private static TransferPayloads.State state(ServerPlayer player, Component note, boolean good, boolean open) {
		MinecraftServer server = player.level().getServer();
		UUID me = player.getUUID();
		List<TransferPayloads.Ship> ships = new ArrayList<>();
		for (ShipLimits.Located located : ShipLimits.locatedInWorld(server, me)) {
			ships.add(ship(server, player, located));
		}
		ships.sort(Comparator.comparingInt(ship -> ship.distance() < 0 ? Integer.MAX_VALUE : ship.distance()));
		List<TransferPayloads.Received> received = Offers.all().stream().filter(offer -> offer.target().equals(me)).limit(TransferPayloads.ROWS)
			.map(offer -> new TransferPayloads.Received(offer.id(), offer.shipName(), offer.blocks(), offer.giverName(),
				(int) Math.max(0L, (offer.end() - server.getTickCount()) / 20L))).toList();
		List<String> players = server.getPlayerList().getPlayers().stream().filter(p -> p != player).map(ServerPlayer::getScoreboardName)
			.sorted(String.CASE_INSENSITIVE_ORDER).limit(TransferPayloads.ROWS).toList();
		return new TransferPayloads.State(ships.stream().limit(TransferPayloads.ROWS).toList(), received, players, note, good, open);
	}

	private static TransferPayloads.Ship ship(MinecraftServer server, ServerPlayer player, ShipLimits.Located located) {
		int distance = located.dimension().equals(player.level().dimension()) ? (int) located.position().distanceTo(player.position()) : -1;
		ShipEntity loaded = Ships.find(server, located.ship());
		if (loaded == null) {
			ShipRegistry.Entry entry = ShipRegistry.get(server).get(located.ship());
			String name = entry == null ? null : entry.name().orElse(null);
			return new TransferPayloads.Ship(located.ship(), Ships.name(name, -1), -1, distance, Texts.of("refused.unloaded"), 0, "");
		}
		Ships.Whole whole = Ships.whole(server, loaded, player.getUUID());
		Offers.Offer offer = Offers.of(located.ship());
		return new TransferPayloads.Ship(located.ship(), Ships.name(Ships.customName(loaded), whole.blocks()), whole.blocks(), distance,
			whole.refusal() == null ? Component.empty() : whole.refusal(), offer == null ? 0 : offer.id(), offer == null ? "" : offer.targetName());
	}
}
