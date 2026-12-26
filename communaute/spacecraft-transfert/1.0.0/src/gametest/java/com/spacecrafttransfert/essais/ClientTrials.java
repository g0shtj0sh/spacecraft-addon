// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert.essais;

import static com.spacecrafttransfert.essais.Stage.check;
import static com.spacecrafttransfert.essais.Stage.expect;

import com.spacecraft.ship.ShipEntity;
import com.spacecrafttransfert.Offers;
import com.spacecrafttransfert.Ships;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.lwjgl.glfw.GLFW;

/** Le parcours d'un joueur dans un vrai client : l'écran, de vrais clics, puis le monde rouvert. */
public final class ClientTrials implements FabricClientGameTest {
	private UUID first, bruno;

	private static ServerPlayer me(net.minecraft.server.MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().filter(p -> !p.getScoreboardName().equals("Bruno") && !p.getScoreboardName().equals("Chloe")).findFirst().orElseThrow();
	}

	/** Clique à (x, y) depuis le coin haut gauche du panneau ; négatif : depuis le bord opposé. */
	private static void click(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			int wide = mc.getWindow().getGuiScaledWidth(), high = mc.getWindow().getGuiScaledHeight(), w = Math.min(380, wide - 12), h = Math.min(220, high - 12);
			double gx = (wide - w) / 2 + (x < 0 ? w + x : x), gy = (high - h) / 2 + (y < 0 ? h + y : y);
			return new double[] {gx * mc.getWindow().getScreenWidth() / wide, gy * mc.getWindow().getScreenHeight() / high};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(10);
	}

	private static void command(ClientGameTestContext context, String command) {
		context.runOnClient(mc -> mc.player.connection.sendCommand(command));
		context.waitTicks(10);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			mc.options.languageCode = "fr_fr";
			mc.getLanguageManager().setSelected("fr_fr");
			mc.reloadResourcePacks();
		});
		context.waitTicks(100);
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			world.getServer().runOnServer(server -> {
				ServerPlayer me = me(server);
				ServerLevel level = me.level();
				ServerPlayer other = Stage.join(level, "Bruno");
				Stage.join(level, "Chloe");
				bruno = other.getUUID();
				ShipEntity one = Stage.build(level, me.blockPosition().offset(3, 1, 3), me, null);
				one.setCustomName(Component.literal("Libellule"));
				first = one.getUUID();
				Stage.build(level, me.blockPosition().offset(-7, 1, 3), me, "rotor");
			});
			context.waitTicks(20);
			world.getServer().runOnServer(server -> com.spacecraft.ship.ShipManager.get(me(server).level()).ships().stream().toList().forEach(Stage::addHead));
			context.waitTicks(20);
			command(context, "transfert");
			context.waitTicks(10);
			context.takeScreenshot("1_ecran");
			click(context, 60, 50);
			click(context, 260, 46);
			context.takeScreenshot("2_choix");
			click(context, -30, -12);
			context.takeScreenshot("3_proposition");
			String chosen = world.getServer().computeOnServer(server -> {
				check(Offers.all().size() == 1, "le clic sur Proposer devrait créer une proposition");
				Offers.Offer offer = Offers.all().getFirst();
				check(offer.targetName().equals("Bruno"), "la proposition devrait viser Bruno : " + offer.targetName());
				expect(Offers.accept(server.getPlayerList().getPlayer(offer.target()), offer.id()), true, "done.received");
				check(bruno.equals(Ships.find(server, offer.ship()).owner()), "Bruno devrait posséder le vaisseau");
				return offer.ship().toString();
			});
			context.waitTicks(25);
			context.takeScreenshot("4_cede");
			context.setScreen(() -> null);
			// Bruno le rend : proposition reçue dans le chat, puis acceptée d'un clic dans l'écran.
			world.getServer().runOnServer(server -> expect(Offers.propose(server.getPlayerList().getPlayer(bruno),
				Ships.find(server, UUID.fromString(chosen)), me(server)), true, "offer.sent"));
			context.waitTicks(10);
			context.takeScreenshot("5_chat");
			command(context, "transfert");
			context.takeScreenshot("6_recue");
			click(context, -90, 40);
			context.takeScreenshot("7_acceptee");
			world.getServer().runOnServer(server -> {
				check(me(server).getUUID().equals(Ships.find(server, UUID.fromString(chosen)).owner()), "le clic sur Accepter devrait rendre le vaisseau");
				// Puis « Libellule » part pour de bon, avant de fermer le monde.
				expect(Offers.propose(me(server), Ships.find(server, first), server.getPlayerList().getPlayer(bruno)), true, "offer.sent");
				expect(Offers.accept(server.getPlayerList().getPlayer(bruno), Offers.of(first).id()), true, "done.received");
			});
			context.setScreen(() -> null);
			context.waitTicks(5);
		}
		try (TestSingleplayerContext world = save.open()) {
			context.waitTicks(40);
			world.getServer().runOnServer(server -> {
				ShipEntity ship = Ships.find(server, first);
				check(ship != null && bruno.equals(ship.owner()) && "Bruno".equals(ship.ownerName()), "le nouveau propriétaire devrait survivre à la sauvegarde");
			});
		}
	}
}
