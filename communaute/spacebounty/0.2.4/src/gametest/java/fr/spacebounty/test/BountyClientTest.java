package fr.spacebounty.test;

import com.mojang.authlib.GameProfile;
import com.spacecraft.registry.ModDamageTypes;
import fr.spacebounty.BountyConfig;
import fr.spacebounty.BountyPayloads.Act;
import fr.spacebounty.BountyPayloads.Do;
import fr.spacebounty.Signal;
import fr.spacebounty.SpaceBounty;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public final class BountyClientTest implements FabricClientGameTest {
	private static final UUID CIBLE = UUID.fromString("11111111-2222-3333-4444-555555555555"), BANDIT = UUID.fromString("99999999-2222-3333-4444-555555555555");
	final List<String> failures = new ArrayList<>();
	ClientGameTestContext context;
	TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext given) {
		context = given;
		if (System.getenv("FILM") != null) {
			new Film(this).run();
			return;
		}
		net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			world = w;
			context.runOnClient(mc -> {
				mc.getLanguageManager().setSelected("fr_fr");
				mc.options.languageCode = "fr_fr";
			});
			var reload = context.computeOnClient(mc -> mc.reloadResourcePacks());
			context.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamemode survival @a");
			if (System.getenv("ESSAI") != null) {
				essai();
				return;
			}
			join(CIBLE, "Cible");
			join(BANDIT, "Bandit");
			String me = me(ServerPlayer::getScoreboardName);
			FakeBank.MONEY.put(me, 5000L);
			FakeBank.MONEY.put("Bandit", 5000L);
			BountyConfig.get().updateSeconds = 5;

			// Le joueur pose une prime avec le menu.
			context.runOnClient(mc -> mc.player.connection.sendCommand("primes"));
			context.waitTicks(15);
			context.takeScreenshot("b-vide");
			check(FakeBank.MONEY.get(me) == 5000, "le solde a bougé en ouvrant le menu");
			click("tab:post");
			context.waitTicks(5);
			click("row:Cible");
			context.waitTicks(3);
			click("plus1000");
			context.takeScreenshot("b-poser");
			click("confirm");
			check(FakeBank.MONEY.get(me) == 5000, "payé sans confirmation");
			context.takeScreenshot("b-confirmer");
			click("confirm");
			context.waitTicks(15);
			context.takeScreenshot("b-posee");
			check(FakeBank.MONEY.get(me) == 4000, "prime non payée : " + FakeBank.MONEY.get(me));

			// Annuler rend tout, taxe comprise.
			act(server(), Act.CANCEL, bounty(CIBLE), 0);
			check(FakeBank.MONEY.get(me) == 5000, "l'annulation ne rend pas tout : " + FakeBank.MONEY.get(me));

			// L'argent se lit même quand le serveur cache les messages des commandes.
			world.getServer().runCommand("gamerule send_command_feedback false");
			check(me(p -> fr.spacebounty.Money.balance(p).orElse(-1)) == 5000, "solde illisible sans les messages des commandes");
			world.getServer().runCommand("gamerule send_command_feedback true");

			// Une banque en panne ne crée pas de prime.
			FakeBank.broken = true;
			act(BANDIT, Act.POST, CIBLE, 1000);
			FakeBank.broken = false;
			check(bounty(CIBLE) == null && FakeBank.MONEY.get("Bandit") == 5000, "prime créée sans paiement");
			act(BANDIT, Act.POST, CIBLE, 50);
			check(bounty(CIBLE) == null, "minimum non respecté");
			act(BANDIT, Act.POST, CIBLE, 1000);
			UUID id = bounty(CIBLE);
			check(id != null && FakeBank.MONEY.get("Bandit") == 4000, "prime du bandit non posée");
			act(BANDIT, Act.ACCEPT, id, 0);
			check(!hunted(CIBLE), "le poseur a pu prendre sa propre prime");
			act(CIBLE, Act.ACCEPT, id, 0);
			check(!hunted(CIBLE), "la cible a pu prendre sa prime");

			// Un membre du groupe SpaceCraft de la cible ne peut pas la traquer.
			group(true);
			act(server(), Act.ACCEPT, id, 0);
			check(!hunted(CIBLE), "un membre du groupe a pu prendre la prime");
			group(false);

			// Accepter depuis le menu, puis regarder le traqueur.
			context.runOnClient(mc -> ClientPlayNetworking.send(new Do(Act.REFRESH, CIBLE, 0)));
			context.waitTicks(15);
			context.takeScreenshot("b-liste");
			click("accept");
			context.waitTicks(15);
			check(hunted(CIBLE), "traque non acceptée");
			check(count(server(), SpaceBounty.TRACKER) == 1, "pas de traqueur");
			context.takeScreenshot("b-traque");
			context.setScreen(() -> null);
			world.getServer().runCommand("tp Cible 700 100 0");
			context.waitTicks(150);
			Signal signal = me(p -> find(p, SpaceBounty.TRACKER).get(SpaceBounty.SIGNAL));
			check(signal != null && signal.radius() >= 150 && signal.radius() <= 500 && Math.hypot(signal.x() - 700, signal.z()) <= signal.radius(), "zone fausse : " + signal);
			context.takeScreenshot("b-traqueur-main");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(5);
			context.takeScreenshot("b-traqueur-3e");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

			world.getServer().runOnServer(s -> clearAlerts());
			world.getServer().runCommand("tp Cible 60 -60 0");
			context.waitTicks(30);
			check(alerted(), "pas d'alerte quand le chasseur est proche");

			// La faille : jeter le palet et en redemander un ne donne pas de nouveau relevé. Abandonner puis reprendre non plus.
			BountyConfig.get().updateSeconds = 180;
			context.waitTicks(130);
			UUID[] ids = {server()};
			Signal kept = me(p -> find(p, SpaceBounty.TRACKER).get(SpaceBounty.SIGNAL));
			for (int i = 0; i < 6; i++) {
				world.getServer().runCommand("clear " + me + " spacebounty:tracker");
				if (i < 3) {
					act(server(), Act.TRACKER, id, 0);
				} else {
					act(server(), Act.ABANDON, id, 0);
					act(server(), Act.ACCEPT, id, 0);
				}
				context.waitTicks(25);
				Signal again = me(p -> find(p, SpaceBounty.TRACKER).get(SpaceBounty.SIGNAL));
				check(kept != null && kept.radius() > 0 && kept.equals(again), "nouveau relevé gratuit : " + kept + " puis " + again);
			}
			// Jeté, puis traque quittée et reprise : un seul palet, et rien par terre.
			world.getServer().runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayer(ids[0]);
				ItemStack stack = find(p, SpaceBounty.TRACKER);
				p.drop(stack.copy(), false);
				stack.setCount(0);
			});
			act(server(), Act.ABANDON, id, 0);
			act(server(), Act.ACCEPT, id, 0);
			context.waitTicks(60);
			check(count(server(), SpaceBounty.TRACKER) == 1 && fallen() == 0, "palet jeté : " + count(server(), SpaceBounty.TRACKER) + " en main, " + fallen() + " au sol");
			// Un double sorti d'un coffre, et le palet d'un autre dans les mains de la cible.
			world.getServer().runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayer(ids[0]);
				ItemStack stack = find(p, SpaceBounty.TRACKER);
				p.getInventory().add(stack.copy());
				s.getPlayerList().getPlayer(CIBLE).getInventory().add(stack.copy());
			});
			check(count(server(), SpaceBounty.TRACKER) == 2 && count(CIBLE, SpaceBounty.TRACKER) == 1, "doubles de test non créés");
			context.waitTicks(25);
			check(count(server(), SpaceBounty.TRACKER) == 1, "un double de palet reste");
			check(count(CIBLE, SpaceBounty.TRACKER) == 0, "la cible garde son propre palet");
			BountyConfig.get().updateSeconds = 5;

			// Une mort sans rapport ne compte pas.
			kill(CIBLE, null, false);
			check(hunted(CIBLE), "une mort seule a compté");
			respawn(CIBLE);
			kill(CIBLE, BANDIT, false);
			check(hunted(CIBLE), "la mort par un autre joueur a compté");
			respawn(CIBLE);
			// La mort par un vaisseau du chasseur compte.
			world.getServer().runCommand("execute at " + me + " run tp Cible ~ ~ ~5");
			kill(CIBLE, server(), true);
			check(!hunted(CIBLE) && bounty(CIBLE) != null, "le crash causé par le chasseur n'a pas compté");
			check(count(server(), SpaceBounty.TRACKER) == 0, "le traqueur reste après la chasse");
			context.takeScreenshot("b-abattue");
			world.getServer().runCommand("execute as " + me + " at @s run tp @s ~ ~ ~ 0 30");
			world.getServer().runCommand("execute at " + me + " run tp @e[type=item] ~-0.6 ~0.2 ~2.6");
			context.waitTicks(14);
			context.takeScreenshot("b-sol");
			// Un objet tombé ne se ramasse qu'après deux secondes.
			context.waitTicks(30);
			world.getServer().runCommand("tp @e[type=item] " + me);
			context.waitTicks(20);
			check(count(server(), SpaceBounty.TAG) == 1, "pas de plaque");
			context.takeScreenshot("b-plaque");

			// Rendre la plaque.
			context.runOnClient(mc -> mc.player.connection.sendCommand("primes"));
			context.waitTicks(15);
			context.takeScreenshot("b-rendre");
			click("redeem");
			context.waitTicks(15);
			check(FakeBank.MONEY.get(me) == 5900, "prime non touchée : " + FakeBank.MONEY.get(me));
			check(bounty(CIBLE) == null && count(server(), SpaceBounty.TAG) == 0, "la plaque peut resservir");
			context.takeScreenshot("b-touchee");
			respawn(CIBLE);
			act(BANDIT, Act.POST, CIBLE, 1000);
			check(bounty(CIBLE) == null, "la cible n'est pas protégée 3 jours");

			// Expiration : l'argent revient.
			act(BANDIT, Act.POST, server(), 1000);
			check(bounty(server()) != null, "prime sur le joueur refusée");
			double days = BountyConfig.get().expireDays;
			BountyConfig.get().expireDays = 0;
			context.waitTicks(30);
			BountyConfig.get().expireDays = days;
			check(bounty(server()) == null && FakeBank.MONEY.get("Bandit") == 4000, "expiration non remboursée : " + FakeBank.MONEY.get("Bandit"));
			// Un redémarrage garde les primes.
			act(BANDIT, Act.POST, server(), 1000);
			context.setScreen(() -> null);
			save = world.getWorldSave();
		}
		try (TestSingleplayerContext again = save.open()) {
			world = again;
			context.waitTicks(20);
			check(bounty(server()) != null, "la prime est perdue au redémarrage");
			photos();
		}
		if (!failures.isEmpty()) {
			throw new AssertionError(failures.size() + " erreur(s) : " + String.join(" | ", failures));
		}
	}

	/** La partie d'essai doit marcher de bout en bout : accepter, tuer à l'épée, ramasser, puis être traqué. */
	private void essai() {
		String me = me(ServerPlayer::getScoreboardName);
		context.runOnClient(mc -> mc.player.connection.sendCommand("essai"));
		context.waitTicks(130);
		UUID lyra = UUID.nameUUIDFromBytes("essai:Lyra".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		context.runOnClient(mc -> mc.player.connection.sendCommand("primes"));
		context.waitTicks(15);
		context.takeScreenshot("e-menu");
		click("row:Lyra");
		click("accept");
		context.waitTicks(20);
		context.setScreen(() -> null);
		check(hunted(lyra), "traque de Lyra non acceptée");
		context.runOnClient(mc -> mc.player.connection.sendCommand("essai aller Lyra"));
		context.waitTicks(40);
		world.getServer().runCommand("execute at Lyra run tp " + me + " ~2 ~ ~ 90 10");
		world.getServer().runCommand("item replace entity " + me + " weapon.mainhand with diamond_sword");
		context.waitTicks(30);
		context.takeScreenshot("e-lyra");
		for (int i = 0; i < 25 && hunted(lyra); i++) {
			context.getInput().pressMouse(0);
			context.waitTicks(15);
		}
		check(!hunted(lyra) && bounty(lyra) != null, "Lyra ne meurt pas à l'épée");
		context.waitTicks(20);
		context.takeScreenshot("e-morte");
		context.runOnClient(mc -> mc.player.connection.sendCommand("essai traque"));
		context.waitTicks(20);
		check(hunted(server()), "la traque sur moi ne démarre pas");
		world.getServer().runOnServer(s -> clearAlerts());
		context.waitTicks(120);
		context.takeScreenshot("e-traque");
		for (int i = 0; i < 40 && !alerted(); i++) {
			context.waitTicks(15);
		}
		context.waitTicks(30);
		context.takeScreenshot("e-proche");
		check(alerted(), "pas d'alerte pendant l'essai");
		check(!world.getServer().computeOnServer(s -> s.getPlayerList().getPlayer(lyra).isDeadOrDying()), "Lyra ne revient pas");
		// D'un monde à l'autre : le palet dit où est la cible, puis guide une fois sur place.
		act(server(), Act.ACCEPT, bounty(uuid("Astra")), 0);
		context.waitTicks(25);
		Signal space = signal();
		check(space.radius() == 500 && space.world().equals("space") && space.height() == 1000, "cible dans l'espace vue de la Terre : " + space);
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slotOf(mc.player)));
		context.waitTicks(15);
		context.takeScreenshot("m-terre-espace");
		context.runOnClient(mc -> mc.player.connection.sendCommand("essai aller Astra"));
		context.waitTicks(60);
		context.takeScreenshot("m-espace");
		world.getServer().runCommand("execute in spacecraft:space_up1 run tp " + me + " 300 -500 300");
		context.waitTicks(100);
		context.takeScreenshot("m-tranche");
		act(server(), Act.ABANDON, bounty(uuid("Astra")), 0);
		act(server(), Act.ACCEPT, bounty(uuid("Ember")), 0);
		context.waitTicks(30);
		Signal nether = signal();
		check(nether.radius() == 500 && nether.world().equals("minecraft:the_nether"), "cible dans le Nether vue de l'espace : " + nether);
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slotOf(mc.player)));
		context.runOnClient(mc -> mc.player.connection.sendCommand("essai aller Ember"));
		context.waitTicks(60);
		context.takeScreenshot("m-nether");
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		world.getServer().runCommand("execute at Ember run tp " + me + " ~2 ~ ~ 90 10");
		context.waitTicks(20);
		for (int i = 0; i < 25 && hunted(uuid("Ember")); i++) {
			context.getInput().pressMouse(0);
			context.waitTicks(15);
		}
		check(!hunted(uuid("Ember")) && bounty(uuid("Ember")) != null, "Ember ne meurt pas dans le Nether");
		context.runOnClient(mc -> mc.player.connection.sendCommand("essai aller Lyra"));
		context.waitTicks(40);
		check(me(p -> p.level().dimension() == net.minecraft.world.level.Level.OVERWORLD), "pas de retour sur Terre");

		// Je tue mon chasseur : son palet ne tombe pas, et il le retrouve en revenant.
		UUID rex = UUID.nameUUIDFromBytes("essai:Rex".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		check(count(rex, SpaceBounty.TRACKER) == 1, "Rex n'a pas de palet");
		world.getServer().runCommand("execute at Rex run tp " + me + " ~1 ~ ~");
		kill(rex, server(), false);
		context.waitTicks(60);
		check(fallen() == 0 && count(server(), SpaceBounty.TRACKER) == 0, "la cible récupère le palet du chasseur");
		context.waitTicks(80);
		check(count(rex, SpaceBounty.TRACKER) == 1, "Rex ne retrouve pas son palet");
		if (!failures.isEmpty()) {
			throw new AssertionError(String.join(" | ", failures));
		}
	}

	/** Des scènes remplies, pour juger l'allure et faire les images. */
	private void photos() {
		String[] names = {"Nova", "Orion", "Vega", "Lyra", "Atlas", "Sirius", "Rigel", "Altair", "Castor"};
		long[] prizes = {12_500, 8000, 45_000, 1200, 3300, 650, 21_000, 900, 5400};
		world.getServer().runOnServer(s -> clearRest(s));
		BountyConfig.get().updateSeconds = 5;
		join(BANDIT, "Bandit");
		FakeBank.MONEY.put("Bandit", 1_000_000L);
		FakeBank.MONEY.put(me(ServerPlayer::getScoreboardName), 64_250L);
		for (int i = 0; i < names.length; i++) {
			UUID id = new UUID(0x1234_5678_9ABCL * (i + 3), 0x9E37_79B9L * (i * 7 + 1));
			join(id, names[i]);
			act(BANDIT, Act.POST, id, prizes[i]);
		}
		UUID vega = new UUID(0x1234_5678_9ABCL * 5, 0x9E37_79B9L * 15), nova = new UUID(0x1234_5678_9ABCL * 3, 0x9E37_79B9L);
		check(bounty(vega) != null, "prime sur Vega absente");
		// Quelqu'un prend la prime posée sur moi : la bannière.
		world.getServer().runCommand("tp Nova 900 100 900");
		act(nova, Act.ACCEPT, bounty(server()), 0);
		context.waitTicks(30);
		context.takeScreenshot("p-traque");
		context.waitTicks(110);
		world.getServer().runCommand("execute as Nova run tp Nova @p[name=" + me(ServerPlayer::getScoreboardName) + "]");
		world.getServer().runCommand("execute at Nova run tp Nova ~40 ~ ~40");
		context.waitTicks(35);
		context.takeScreenshot("p-proche");
		context.waitTicks(120);
		context.runOnClient(mc -> mc.player.connection.sendCommand("primes"));
		context.waitTicks(15);
		click("row:Vega");
		context.waitTicks(8);
		context.takeScreenshot("p-menu");
		click("accept");
		context.waitTicks(15);
		context.takeScreenshot("p-acceptee");
		click("abandon");
		context.takeScreenshot("p-abandon");
		click("tab:post");
		click("row:Bandit");
		context.getInput().pressKey(GLFW.GLFW_KEY_DOWN);
		context.waitTicks(4);
		context.takeScreenshot("p-poser");
		context.setScreen(() -> null);
		world.getServer().runCommand("tp Vega 260 80 300");
		context.waitTicks(130);
		context.takeScreenshot("p-radar");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(5);
		context.takeScreenshot("p-3e");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		world.getServer().runCommand("tp Vega 90 80 60");
		context.waitTicks(130);
		context.takeScreenshot("p-dedans");
		context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		context.waitTicks(3);
		double[] slot = context.computeOnClient(mc -> new double[] {((mc.getWindow().getGuiScaledWidth() - 176) / 2 + 16) * mc.getWindow().getGuiScale(), ((mc.getWindow().getGuiScaledHeight() - 166) / 2 + 150) * mc.getWindow().getGuiScale()});
		context.getInput().setCursorPos(slot[0], slot[1]);
		context.waitTicks(4);
		context.takeScreenshot("p-inventaire");
		context.setScreen(() -> null);
		world.getServer().runCommand("execute in minecraft:the_nether run tp Vega 0 100 0");
		context.waitTicks(30);
		context.takeScreenshot("p-perdu");
	}

	private static void clearRest(net.minecraft.server.MinecraftServer s) {
		try {
			Class<?> type = Class.forName("fr.spacebounty.BountyBook");
			var get = type.getDeclaredMethod("get", net.minecraft.server.MinecraftServer.class);
			var resting = type.getDeclaredField("resting");
			get.setAccessible(true);
			resting.setAccessible(true);
			((java.util.Map<?, ?>) resting.get(get.invoke(null, s))).clear();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void clearAlerts() {
		try {
			var next = Class.forName("fr.spacebounty.BountyService").getDeclaredField("NEXT_ALERT");
			next.setAccessible(true);
			((java.util.Map<?, ?>) next.get(null)).clear();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** L'alerte part quand l'heure de la prochaine est notée pour cette prime. */
	private boolean alerted() {
		return world.getServer().computeOnServer(s -> {
			try {
				var next = Class.forName("fr.spacebounty.BountyService").getDeclaredField("NEXT_ALERT");
				next.setAccessible(true);
				return !((java.util.Map<?, ?>) next.get(null)).isEmpty();
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	private void group(boolean join) {
		UUID me = server();
		world.getServer().runOnServer(s -> {
			var book = com.spacecraft.group.GroupRegistry.get(s).book();
			long now = System.currentTimeMillis();
			UUID id = new UUID(7, 7);
			if (join) {
				com.spacecraft.group.GroupRules.create(book, CIBLE, "Cible", "Equipage", id, now, u -> false);
				com.spacecraft.group.GroupRules.invite(book, CIBLE, "Cible", me, "Moi", now);
				com.spacecraft.group.GroupRules.accept(book, me, "Moi", id, now, u -> false);
				if (!book.get(id).isMember(me)) {
					throw new AssertionError("groupe de test non créé");
				}
			} else {
				com.spacecraft.group.GroupRules.kick(book, CIBLE, me);
				if (book.groupOf(me) != null) {
					throw new AssertionError("toujours dans le groupe");
				}
			}
		});
	}

	void check(boolean ok, String failure) {
		if (!ok) {
			failures.add(failure);
		}
	}

	/** Clic sur un bouton du menu, là où il est dessiné. */
	private void click(String key) {
		double[] at = context.computeOnClient(mc -> {
			int[] spot = mc.gui.screen() instanceof fr.spacebounty.client.BountyScreen screen ? screen.find(key) : null;
			double scale = mc.getWindow().getGuiScale();
			return spot == null ? null : new double[] {spot[0] * scale, spot[1] * scale};
		});
		if (at == null) {
			failures.add("bouton absent : " + key);
			return;
		}
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(0);
		context.waitTicks(3);
	}

	UUID server() {
		return context.computeOnClient(mc -> mc.player.getUUID());
	}

	<T> T me(Function<ServerPlayer, T> question) {
		UUID id = server();
		return world.getServer().computeOnServer(s -> question.apply(s.getPlayerList().getPlayer(id)));
	}

	void join(UUID id, String name) {
		world.getServer().runOnServer(s -> {
			GameProfile profile = new GameProfile(id, name);
			ServerPlayer player = new ServerPlayer(s, s.overworld(), profile, ClientInformation.createDefault());
			Connection connection = new Connection(PacketFlow.SERVERBOUND);
			new FakeChannel(connection);
			s.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
		});
		context.waitTicks(3);
	}

	void act(UUID who, Act act, UUID subject, long amount) {
		world.getServer().runOnServer(s -> {
			try {
				var handle = Class.forName("fr.spacebounty.BountyService").getDeclaredMethod("handle", ServerPlayer.class, Do.class);
				handle.setAccessible(true);
				handle.invoke(null, s.getPlayerList().getPlayer(who), new Do(act, subject == null ? new UUID(0, 0) : subject, amount));
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		// Le serveur ignore deux demandes trop rapprochées.
		try {
			Thread.sleep(250);
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
		context.waitTicks(2);
	}

	private Object[] entry(UUID target) {
		return world.getServer().computeOnServer(s -> {
			try {
				Class<?> type = Class.forName("fr.spacebounty.BountyBook");
				var get = type.getDeclaredMethod("get", net.minecraft.server.MinecraftServer.class);
				get.setAccessible(true);
				var list = type.getDeclaredField("bounties");
				list.setAccessible(true);
				for (Object o : (List<?>) list.get(get.invoke(null, s))) {
					fr.spacebounty.Bounty b = (fr.spacebounty.Bounty) o;
					if (b.target().id().equals(target)) {
						return new Object[] {b.id(), b.state()};
					}
				}
				return null;
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	UUID bounty(UUID target) {
		Object[] found = entry(target);
		return found == null ? null : (UUID) found[0];
	}

	boolean hunted(UUID target) {
		Object[] found = entry(target);
		return found != null && found[1] == fr.spacebounty.Bounty.State.HUNTED;
	}

	private void kill(UUID victim, UUID by, boolean crash) {
		world.getServer().runOnServer(s -> {
			ServerPlayer target = s.getPlayerList().getPlayer(victim), killer = by == null ? null : s.getPlayerList().getPlayer(by);
			var sources = target.level().damageSources();
			var source = crash ? sources.source(ModDamageTypes.SHIP_CRASH, killer, killer) : killer == null ? sources.fellOutOfWorld() : sources.playerAttack(killer);
			target.setHealth(0);
			target.die(source);
		});
		context.waitTicks(3);
	}

	private static UUID uuid(String name) {
		return UUID.nameUUIDFromBytes(("essai:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	private Signal signal() {
		return me(p -> find(p, SpaceBounty.TRACKER).getOrDefault(SpaceBounty.SIGNAL, Signal.LOST));
	}

	private static int slotOf(net.minecraft.world.entity.player.Player player) {
		for (int i = 0; i < 9; i++) {
			if (player.getInventory().getItem(i).is(SpaceBounty.TRACKER)) {
				return i;
			}
		}
		return 0;
	}

	private int fallen() {
		return world.getServer().computeOnServer(s -> {
			int n = 0;
			for (var e : s.overworld().getAllEntities()) {
				n += e instanceof net.minecraft.world.entity.item.ItemEntity item && item.getItem().is(SpaceBounty.TRACKER) ? 1 : 0;
			}
			return n;
		});
	}

	void respawn(UUID id) {
		world.getServer().runOnServer(s -> s.getPlayerList().respawn(s.getPlayerList().getPlayer(id), false, net.minecraft.world.entity.Entity.RemovalReason.KILLED));
		context.waitTicks(3);
	}

	static ItemStack find(ServerPlayer player, Item item) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (player.getInventory().getItem(i).is(item)) {
				return player.getInventory().getItem(i);
			}
		}
		return ItemStack.EMPTY;
	}

	int count(UUID who, Item item) {
		return world.getServer().computeOnServer(s -> {
			int n = 0;
			var inventory = s.getPlayerList().getPlayer(who).getInventory();
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				n += inventory.getItem(i).is(item) ? 1 : 0;
			}
			return n;
		});
	}
}
