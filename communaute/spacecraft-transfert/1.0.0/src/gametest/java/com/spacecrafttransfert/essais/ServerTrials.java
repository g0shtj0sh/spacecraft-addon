// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert.essais;

import static com.spacecrafttransfert.essais.Stage.check;
import static com.spacecrafttransfert.essais.Stage.expect;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.ShipRegistry;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.Endpoint;
import com.spacecraft.ship.dock.LocalTransform;
import com.spacecraft.ship.limit.ShipLimitSettings;
import com.spacecraft.ship.limit.ShipLimits;
import com.spacecrafttransfert.Offers;
import com.spacecrafttransfert.Ships;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class ServerTrials {
	private static void run(ServerPlayer player, String command) {
		player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
	}

	private static void leave(ServerPlayer... players) {
		for (ServerPlayer player : players) {
			player.level().getServer().getPlayerList().remove(player);
		}
	}

	/** Proposer, refuser, annuler, accepter : les droits, le registre et les limites de SpaceCraft suivent. */
	@GameTest
	public void transfer(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		ShipSettings.shipProtection = ShipSettings.Protection.ON;
		ServerPlayer alice = Stage.join(level, "Alice"), bruno = Stage.join(level, "Bruno"), chloe = Stage.join(level, "Chloe");
		ShipEntity ship = Stage.build(level, helper.absolutePos(new BlockPos(1, 2, 1)), alice, null);
		check(alice.getUUID().equals(ship.owner()), "Alice devrait posséder le vaisseau");
		check(ShipOwnership.mayPilot(alice, ship) && !ShipOwnership.mayPilot(bruno, ship), "droits de départ");

		expect(Offers.propose(alice, null, bruno), false, "refused.no_ship");
		expect(Offers.propose(alice, ship, alice), false, "refused.self");
		expect(Offers.propose(bruno, ship, chloe), false, "refused.not_owner");

		expect(Offers.propose(alice, ship, bruno), true, "offer.sent");
		expect(Offers.propose(alice, ship, chloe), false, "refused.already");
		int first = Offers.of(ship.getUUID()).id();
		expect(Offers.accept(chloe, first), false, "refused.no_offer");
		expect(Offers.accept(alice, first), false, "refused.no_offer");
		expect(Offers.cancel(bruno, first), false, "refused.no_offer");
		run(bruno, "transfert refuser");
		check(Offers.of(ship.getUUID()) == null && alice.getUUID().equals(ship.owner()), "le refus ne change rien");

		expect(Offers.propose(alice, ship, bruno), true, "offer.sent");
		run(alice, "transfert annuler");
		expect(Offers.accept(bruno, first + 1), false, "refused.no_offer");

		// Limite d'un vaisseau : Bruno en a déjà un, puis elle est levée.
		ShipEntity other = Stage.build(level, helper.absolutePos(new BlockPos(1, 5, 1)), bruno, null);
		ShipLimitSettings.DEFAULT_LIMIT.set(1);
		expect(Offers.propose(alice, ship, bruno), false, "refused.their_limit");
		ShipLimitSettings.DEFAULT_LIMIT.reset();
		expect(Offers.propose(alice, ship, bruno), true, "offer.sent");
		ShipLimitSettings.DEFAULT_LIMIT.set(1);
		check(!Offers.accept(bruno, Offers.of(ship.getUUID()).id()).good() && alice.getUUID().equals(ship.owner()), "la limite vaut aussi à l'acceptation");
		ShipLimitSettings.DEFAULT_LIMIT.reset();

		run(bruno, "transfert accepter");
		check(bruno.getUUID().equals(ship.owner()) && "Bruno".equals(ship.ownerName()), "Bruno devrait posséder le vaisseau");
		check(!ShipOwnership.mayPilot(alice, ship) && ShipOwnership.mayPilot(bruno, ship), "les droits suivent");
		check(ShipRegistry.get(server).get(ship.getUUID()).owner().orElseThrow().equals(bruno.getUUID()), "le registre suit");
		check(ShipLimits.ownedInWorld(server, bruno.getUUID()).size() == 2 && ShipLimits.ownedInWorld(server, alice.getUUID()).isEmpty(), "le décompte suit");
		check(Offers.all().stream().noneMatch(offer -> offer.ship().equals(ship.getUUID())), "la proposition est close");

		// Trois propositions par minute à un même joueur, puis il faut attendre.
		for (int i = 0; i < 3; i++) {
			expect(Offers.propose(bruno, ship, chloe), true, "offer.sent");
			run(bruno, "transfert annuler");
		}
		expect(Offers.propose(bruno, ship, chloe), false, "refused.too_fast");

		// Un départ annule la proposition ; un vaisseau disparu aussi.
		expect(Offers.propose(bruno, ship, alice), true, "offer.sent");
		leave(alice);
		check(Offers.of(ship.getUUID()) == null, "le départ annule la proposition");
		expect(Offers.propose(bruno, other, chloe), false, "refused.too_fast");
		ServerPlayer david = Stage.join(level, "David");
		expect(Offers.propose(bruno, other, david), true, "offer.sent");
		int lost = Offers.of(other.getUUID()).id();
		other.discard();
		expect(Offers.accept(david, lost), false, "offer.lost");
		ship.discard();
		leave(bruno, chloe, david);
		helper.succeed();
	}

	/** Un vaisseau amarré, ou dont une partie manque, ne se cède pas ; il le peut dès que l'obstacle disparaît. */
	@GameTest
	public void obstacles(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer eva = Stage.join(level, "Eva"), farid = Stage.join(level, "Farid");
		ShipEntity ship = Stage.build(level, helper.absolutePos(new BlockPos(1, 2, 1)), eva, null);
		ShipEntity partner = Stage.build(level, helper.absolutePos(new BlockPos(1, 5, 1)), farid, null);
		Endpoint ground = new Endpoint.WorldEndpoint(level.dimension(), BlockPos.ZERO);
		expect(Offers.propose(eva, ship, farid), true, "offer.sent");
		int id = Offers.of(ship.getUUID()).id();
		link(ship, DockLink.Kind.CONNECTOR, new Endpoint.ShipEndpoint(partner.getUUID()));
		expect(Offers.accept(farid, id), false, "offer.not_ready");
		check(eva.getUUID().equals(ship.owner()), "rien ne change tant que le vaisseau est amarré");
		ship.dock().removeLinks(link -> true);
		link(ship, DockLink.Kind.CONNECTOR, ground);
		check(Stage.key(Ships.whole(level.getServer(), ship, eva.getUUID()).refusal()).equals("refused.docked"), "amarré à une base");
		ship.dock().removeLinks(link -> true);
		link(ship, DockLink.Kind.JOINT, ground);
		check(Stage.key(Ships.whole(level.getServer(), ship, eva.getUUID()).refusal()).equals("refused.base_part"), "tête d'une base");
		ship.dock().removeLinks(link -> true);
		link(ship, DockLink.Kind.JOINT, new Endpoint.ShipEndpoint(UUID.randomUUID()));
		check(Stage.key(Ships.whole(level.getServer(), ship, eva.getUUID()).refusal()).equals("refused.part_unloaded"), "partie absente");
		ship.dock().removeLinks(link -> true);
		link(ship, DockLink.Kind.JOINT, new Endpoint.ShipEndpoint(partner.getUUID()));
		check(Stage.key(Ships.whole(level.getServer(), ship, eva.getUUID()).refusal()).equals("refused.mixed"), "partie d'un autre joueur");
		ship.dock().removeLinks(link -> true);
		link(ship, DockLink.Kind.GEAR, ground);
		check(Ships.whole(level.getServer(), ship, eva.getUUID()).refusal() == null, "posé sur son train, un vaisseau se cède");
		ship.dock().removeLinks(link -> true);
		expect(Offers.accept(farid, id), true, "done.received");
		check(farid.getUUID().equals(ship.owner()), "Farid devrait posséder le vaisseau");
		ship.discard();
		partner.discard();
		leave(eva, farid);
		helper.succeed();
	}

	private static void link(ShipEntity ship, DockLink.Kind kind, Endpoint other) {
		ship.dock().addLink(new DockLink(kind, BlockPos.ZERO, other, BlockPos.ZERO, LocalTransform.IDENTITY, false));
	}

	/** Un vrai rotor : sa tête, vaisseau à part pour SpaceCraft, change de main avec le reste. */
	@GameTest(maxTicks = 200)
	public void rotor(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer gaelle = Stage.join(level, "Gaelle"), hugo = Stage.join(level, "Hugo");
		ShipEntity ship = Stage.build(level, helper.absolutePos(new BlockPos(1, 2, 1)), gaelle, "rotor");
		helper.runAfterDelay(5, () -> Stage.addHead(ship));
		helper.runAfterDelay(30, () -> {
			Ships.Whole whole = Ships.whole(level.getServer(), ship, gaelle.getUUID());
			check(whole.parts().size() == 2, "le rotor devrait porter une tête : " + whole.parts().size() + " partie(s), liens " + ship.dock().links());
			ShipEntity head = whole.parts().stream().filter(part -> part != ship).findFirst().orElseThrow();
			check(Ships.whole(level.getServer(), head, gaelle.getUUID()).root() == ship, "désigner la tête désigne le vaisseau");
			expect(Offers.propose(gaelle, head, hugo), true, "offer.sent");
			run(hugo, "transfert accepter");
			check(hugo.getUUID().equals(ship.owner()) && hugo.getUUID().equals(head.owner()), "la tête suit le vaisseau");
			check(ShipLimits.ownedInWorld(level.getServer(), hugo.getUUID()).size() == 1, "la tête ne compte pas comme un vaisseau de plus");
			head.discard();
			ship.discard();
			leave(gaelle, hugo);
			helper.succeed();
		});
	}

	/** Sans réponse, la proposition tombe au bout de deux minutes. */
	@GameTest(maxTicks = Offers.LIFETIME + 100)
	public void expiry(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer iris = Stage.join(level, "Iris"), jules = Stage.join(level, "Jules");
		ShipEntity ship = Stage.build(level, helper.absolutePos(new BlockPos(1, 2, 1)), iris, null);
		expect(Offers.propose(iris, ship, jules), true, "offer.sent");
		helper.runAfterDelay(Offers.LIFETIME - 40, () -> check(Offers.of(ship.getUUID()) != null, "encore valable"));
		helper.runAfterDelay(Offers.LIFETIME + 40, () -> {
			check(Offers.of(ship.getUUID()) == null && iris.getUUID().equals(ship.owner()), "expirée, sans effet");
			ship.discard();
			leave(iris, jules);
			helper.succeed();
		});
	}
}
