package fr.spacechat.test;

import fr.spacechat.ChatTabs;
import fr.spacechat.mixin.ChatComponentInvoker;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;

public final class ChatClientTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext given) {
		context = given;
		context.getInput().resizeWindow(1280, 720);
		if ("film".equals(System.getenv("CHAT_TEST"))) {
			film();
			return;
		}
		try (TestSingleplayerContext single = context.worldBuilder()
				.adjustSettings(s -> s.setAllowCommands(true)).create()) {
			world = single;
			command("time set noon");
			command("team add equipage \"Equipage\"");
			command("team modify equipage color aqua");
			command("team modify equipage prefix [{\"text\":\"[\",\"color\":\"gray\"},{\"text\":\"Pilote\",\"color\":\"gold\"},{\"text\":\"] \",\"color\":\"gray\"}]");
			command("team join equipage @a");
			context.waitTicks(60);

			// Des messages des trois sortes.
			command("say Bienvenue sur le serveur !");
			privateFrom("Lyra", "Tu viens à la station ce soir ?");
			context.runOnClient(mc -> mc.player.connection.sendCommand("teammsg Salut l'équipage, on décolle dans 5 min"));
			command("say Le marché ouvre à 18h");
			context.runOnClient(mc -> mc.player.connection.sendChat("Quelqu'un a du nickel à vendre ?"));
			context.waitTicks(5);
			privateFrom("Orion", "Tu as trouvé une épave ?");
			privateFrom("Lyra", "Je t'attends au hangar");
			context.waitTicks(20);

			List<String> ids = context.computeOnClient(mc -> ChatTabs.tabs().stream().map(ChatTabs.Tab::id).toList());
			System.out.println("CHAT onglets : " + ids);
			check(ids.contains(ChatTabs.GROUP), "pas d'onglet Groupe");
			List<String> texts = context.computeOnClient(mc -> invoker(mc).spacechat$all().stream().map(m -> m.content().getString()).toList());
			System.out.println("CHAT textes : " + texts);
			check(texts.stream().noneMatch(t -> t.contains("whispers") || t.contains("chuchote") || t.contains("->") || t.contains("<Player0>")), "il reste des « chuchote » ou des flèches");
			check(texts.contains("Lyra  Tu viens à la station ce soir ?"), "le message privé n'est pas au format « pseudo  message »");
			check(texts.contains("[Pilote] Player0  Quelqu'un a du nickel à vendre ?"), "le tag d'équipe du serveur a disparu en Général");
			String click = context.computeOnClient(mc -> invoker(mc).spacechat$all().stream()
				.filter(m -> m.content().getString().startsWith("Lyra")).findFirst()
				.map(m -> String.valueOf(m.content().getSiblings().getFirst().getStyle().getClickEvent())).orElse(""));
			System.out.println("CHAT clic sur Lyra : " + click);
			check(click.contains("/msg Lyra "), "cliquer sur un pseudo ne prépare pas /msg");
			check(ids.contains("pm:Lyra") && ids.contains("pm:Orion"), "pas d'onglets de messages privés");
			int[] counts = context.computeOnClient(mc -> new int[] {ChatTabs.unread(ChatTabs.GROUP), ChatTabs.unread("pm:Lyra"), ChatTabs.unread("pm:Orion")});
			System.out.println("CHAT non lus : groupe=" + counts[0] + " Lyra=" + counts[1] + " Orion=" + counts[2]);
			check(counts[0] == 1 && counts[1] == 2 && counts[2] == 1, "compteurs faux");
			check(visibleChannels().stream().allMatch(ChatTabs.GENERAL::equals), "chat fermé : le Général montre des messages privés ou de groupe : " + visibleChannels());
			context.takeScreenshot("01-chat-ferme");

			// Chat ouvert : seulement l'onglet Général.
			context.setScreen(() -> new ChatScreen("", false));
			context.waitTicks(10);
			check(visibleChannels().stream().allMatch(ChatTabs.GENERAL::equals), "Général montre d'autres messages : " + visibleChannels());
			check(stored(ChatTabs.GROUP) == 1 && stored("pm:Lyra") == 2, "des messages cachés ont été perdus");
			context.takeScreenshot("02-onglet-general");

			// Onglet Groupe, puis on écrit au groupe.
			context.runOnClient(mc -> ChatTabs.select(ChatTabs.GROUP));
			context.waitTicks(5);
			check(visibleChannels().stream().allMatch(ChatTabs.GROUP::equals) && !visibleChannels().isEmpty(), "Groupe mal filtré : " + visibleChannels());
			check(context.computeOnClient(mc -> ChatTabs.unread(ChatTabs.GROUP)) == 0, "le compteur du groupe ne s'efface pas");
			context.runOnClient(mc -> ((ChatScreen) mc.gui.screen()).handleChatInput("Prêt ! Je prends le cargo.", true));
			context.waitTicks(20);
			check(stored(ChatTabs.GROUP) == 2, "le message tapé dans Groupe n'est pas parti au groupe (" + stored(ChatTabs.GROUP) + ")");
			context.takeScreenshot("03-onglet-groupe");

			// Conversation privée.
			context.runOnClient(mc -> ChatTabs.select("pm:Lyra"));
			context.waitTicks(5);
			check(visibleChannels().stream().allMatch("pm:Lyra"::equals) && visibleChannels().size() == 2, "conversation mal filtrée : " + visibleChannels());
			context.takeScreenshot("04-message-prive");

			// Fermer une conversation.
			context.runOnClient(mc -> ChatTabs.close("pm:Orion"));
			List<String> after = context.computeOnClient(mc -> ChatTabs.tabs().stream().map(ChatTabs.Tab::id).toList());
			check(!after.contains("pm:Orion"), "l'onglet Orion ne se ferme pas");

			// Chat fermé sur le Général : ni messages privés ni messages du groupe.
			context.runOnClient(mc -> ChatTabs.select(ChatTabs.GENERAL));
			context.setScreen(() -> null);
			context.waitTicks(5);
			check(visibleChannels().stream().allMatch(ChatTabs.GENERAL::equals) && !visibleChannels().isEmpty(), "chat fermé : le Général montre encore d'autres messages : " + visibleChannels());
			check(stored(ChatTabs.GROUP) == 2 && stored("pm:Lyra") == 2, "chat fermé : des messages ont été perdus");
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("SpaceChat : " + String.join(" | ", failures));
		}
	}

	// ---------------------------------------------------------------- la vidéo

	private final List<String> cursorRows = new ArrayList<>();
	private double cursorX = -1;
	private double cursorY = -1;
	private int frames;

	private void frame(String scene, boolean click) {
		String name = scene + "-" + String.format("%03d", frames++);
		context.takeScreenshot(name);
		cursorRows.add(name + "," + (int) cursorX + "," + (int) cursorY + "," + (click ? 1 : 0));
		context.waitTicks(1);
	}

	private void hold(String scene, int count) {
		for (int i = 0; i < count; i++) {
			frame(scene, false);
		}
	}

	/** Déplace la vraie souris jusqu'à un point (en coordonnées d'interface), en douceur. */
	private void moveTo(String scene, double guiX, double guiY, int steps) {
		int scale = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		double tx = guiX * scale;
		double ty = guiY * scale;
		double sx = cursorX < 0 ? 640 : cursorX;
		double sy = cursorY < 0 ? 420 : cursorY;
		for (int i = 1; i <= steps; i++) {
			double t = i / (double) steps;
			double e = t * t * (3 - 2 * t);
			cursorX = sx + (tx - sx) * e;
			cursorY = sy + (ty - sy) * e;
			context.getInput().setCursorPos(cursorX, cursorY);
			frame(scene, false);
		}
	}

	private void click(String scene) {
		context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
		frame(scene, true);
	}

	private void moveToTab(String scene, String id, boolean close) {
		int[] box = context.computeOnClient(mc -> ChatTabs.bounds(id, close));
		if (box == null) {
			failures.add("onglet introuvable pour la vidéo : " + id);
			return;
		}
		moveTo(scene, box[0] + box[2] / 2.0, box[1] + box[3] / 2.0, 18);
	}

	private void type(String scene, String text) {
		for (char c : text.toCharArray()) {
			context.getInput().typeChar(c);
			frame(scene, false);
		}
	}

	private void send(net.minecraft.resources.ResourceKey<ChatType> type, Component name, Component target, String text) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ChatType.Bound bound = ChatType.bind(type, server.registryAccess(), name);
			if (target != null) {
				bound = bound.withTargetName(target);
			}
			player.sendChatMessage(OutgoingChatMessage.create(PlayerChatMessage.system(text)), false, bound);
		});
	}

	private void film() {
		try (TestSingleplayerContext single = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> { s.setSeed("spacechat"); s.setAllowCommands(true); }).create()) {
			world = single;
			for (String rule : new String[] {"send_command_feedback", "sendCommandFeedback", "log_admin_commands", "logAdminCommands"}) {
				command("gamerule " + rule + " false");
			}
			command("gamerule doDaylightCycle false");
			command("time set 3000");
			command("gamemode creative @a");
			command("team add equipage \"Equipage\"");
			command("team modify equipage color aqua");
			command("team modify equipage prefix [{\"text\":\"[\",\"color\":\"gray\"},{\"text\":\"Pilote\",\"color\":\"gold\"},{\"text\":\"] \",\"color\":\"gray\"}]");
			command("team join equipage @a");
			command("execute as @a at @s run tp @s ~ ~ ~ 140 -4");
			context.waitTicks(80);
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			context.runOnClient(mc -> ChatTabs.reset());
			Component team = Component.literal("Equipage");
			int nova = 0x55FFFF;

			// a : chat fermé, les messages arrivent.
			hold("a", 12);
			send(ChatType.CHAT, Component.literal("Kai"), null, "Quelqu'un vend du nickel ?");
			hold("a", 16);
			send(ChatType.TEAM_MSG_COMMAND_INCOMING, Component.literal("Nova").withColor(nova), team, "Rendez-vous au hangar 3");
			hold("a", 16);
			send(ChatType.MSG_COMMAND_INCOMING, Component.literal("Lyra"), null, "Tu viens à la station ce soir ?");
			hold("a", 16);
			command("say Le marché ouvre à 18h");
			hold("a", 16);
			send(ChatType.MSG_COMMAND_INCOMING, Component.literal("Orion"), null, "Tu as trouvé une épave ?");
			hold("a", 16);
			send(ChatType.MSG_COMMAND_INCOMING, Component.literal("Lyra"), null, "Je t'attends au hangar");
			hold("a", 30);

			// b : on ouvre le chat.
			context.setScreen(() -> new ChatScreen("", false));
			hold("b", 55);

			// c : onglet Groupe.
			moveToTab("c", ChatTabs.GROUP, false);
			click("c");
			hold("c", 40);

			// d : on écrit au groupe.
			type("d", "On décolle dans 5 minutes !");
			hold("d", 8);
			context.runOnClient(mc -> {
				ChatScreen chat = (ChatScreen) mc.gui.screen();
				chat.handleChatInput("On décolle dans 5 minutes !", true);
				((fr.spacechat.mixin.ChatScreenAccessor) chat).spacechat$input().setValue("");
			});
			hold("d", 20);
			send(ChatType.TEAM_MSG_COMMAND_INCOMING, Component.literal("Nova").withColor(nova), team, "Ok, je chauffe les moteurs");
			hold("d", 34);

			// e : conversation privée.
			send(ChatType.MSG_COMMAND_INCOMING, Component.literal("Lyra"), null, "Tu as pris de l'oxygène ?");
			hold("e", 22);
			moveToTab("e", "pm:Lyra", false);
			click("e");
			hold("e", 26);
			type("e", "Oui, deux bouteilles");
			hold("e", 8);
			context.runOnClient(mc -> ((fr.spacechat.mixin.ChatScreenAccessor) mc.gui.screen()).spacechat$input().setValue(""));
			send(ChatType.MSG_COMMAND_OUTGOING, context.computeOnClient(mc -> mc.player.getDisplayName()), Component.literal("Lyra"), "Oui, deux bouteilles");
			hold("e", 34);

			// f : survol d'un pseudo.
			int height = context.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
			moveTo("f", 12, height - 40 - 9 - 4.5, 18);
			hold("f", 55);

			// g : fermer la conversation d'Orion.
			moveToTab("g", "pm:Orion", true);
			click("g");
			hold("g", 36);

			// h : on referme le chat.
			cursorX = -1;
			cursorY = -1;
			context.setScreen(() -> null);
			hold("h", 50);
			try {
				java.nio.file.Files.write(java.nio.file.Path.of("cursor.csv"), cursorRows);
			} catch (java.io.IOException failure) {
				throw new RuntimeException(failure);
			}
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("SpaceChat film : " + String.join(" | ", failures));
		}
	}

	private static ChatComponentInvoker invoker(Minecraft mc) {
		return (ChatComponentInvoker) mc.gui.hud.getChat();
	}

	private List<String> visibleChannels() {
		// Le vrai filtre du chat de Minecraft, celui qui décide de ce qui s'affiche.
		return context.computeOnClient(mc -> invoker(mc).spacechat$all().stream()
			.filter(invoker(mc).spacechat$filter()).map(ChatTabs::channelOf).toList());
	}

	private int stored(String channel) {
		return context.computeOnClient(mc -> (int) invoker(mc).spacechat$all().stream()
			.map(ChatTabs::channelOf).filter(channel::equals).count());
	}

	/** Un message privé reçu d'un joueur (le serveur l'envoie comme un vrai /msg). */
	private void privateFrom(String name, String text) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ChatType.Bound bound = ChatType.bind(ChatType.MSG_COMMAND_INCOMING, server.registryAccess(), Component.literal(name));
			player.sendChatMessage(OutgoingChatMessage.create(PlayerChatMessage.system(text)), false, bound);
		});
		context.waitTicks(3);
	}

	private void command(String command) {
		world.getServer().runCommand(command);
	}

	private void check(boolean ok, String failure) {
		if (!ok) {
			failures.add(failure);
			System.out.println("CHAT ECHEC " + failure);
		}
	}
}
