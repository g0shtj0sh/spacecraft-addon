package fr.spacechat;

import fr.spacechat.mixin.ChatScreenAccessor;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.scores.PlayerTeam;
import org.jspecify.annotations.Nullable;

/**
 * Les onglets du chat : Général, Groupe (l'équipe du joueur, donc son groupe SpaceCraft)
 * et une conversation par joueur en message privé.
 *
 * Tout se passe chez le joueur : les messages arrivent comme d'habitude, l'onglet
 * dépend seulement de leur type (chat, /teammsg, /msg). Rien à installer sur le serveur.
 */
public final class ChatTabs {
	public static final String GENERAL = "general";
	public static final String GROUP = "group";
	public static final String PRIVATE = "pm:";
	private static final String LOG_PREFIX = "spacechat:";

	private static final int AMBER = 0xFFFFB000;
	private static final int GROUP_COLOR = 0x4FC3F7;
	private static final int PRIVATE_COLOR = 0xC792EA;

	public record Tab(String id, String label, int color, boolean closable) {
	}

	private record Hit(String id, int x, int y, int w, int h, boolean close) {
		boolean contains(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	private static final List<String> privates = new ArrayList<>();
	private static final Map<String, Integer> unread = new HashMap<>();
	private static final List<Hit> hits = new ArrayList<>();
	private static String active = GENERAL;
	private static @Nullable String pending;
	private static @Nullable Component pendingText;
	private static final int[] NAME_COLORS = {0x7FDBFF, 0x9BE564, 0xFF9F68, 0xF78FB3, 0xC792EA, 0x6FE3C1, 0xFFD166, 0x82AAFF, 0xFF6B6B, 0xB8E994};
	private static boolean open;
	private static WeakReference<ChatScreen> screen = new WeakReference<>(null);

	private ChatTabs() {
	}

	// ---------------------------------------------------------------- tri des messages

	public static String channelFor(ChatType.Bound bound) {
		Holder<ChatType> type = bound.chatType();
		if (type.is(ChatType.TEAM_MSG_COMMAND_INCOMING) || type.is(ChatType.TEAM_MSG_COMMAND_OUTGOING)) {
			return GROUP;
		}
		if (type.is(ChatType.MSG_COMMAND_INCOMING)) {
			return PRIVATE + bound.name().getString();
		}
		if (type.is(ChatType.MSG_COMMAND_OUTGOING)) {
			return PRIVATE + bound.targetName().map(Component::getString).orElse("?");
		}
		return GENERAL;
	}

	/**
	 * Le message tel qu'il s'affiche : seulement le pseudo en couleur, puis le texte.
	 * Plus de « chuchote », de flèche ni de nom d'équipe : l'onglet et la barre de couleur suffisent.
	 * Le détail (canal, heure) apparaît en survolant le pseudo.
	 */
	public static void prepare(String channel, ChatType.Bound bound, @Nullable Component content, @Nullable String senderName) {
		Holder<ChatType> type = bound.chatType();
		if (content == null || type.is(ChatType.EMOTE_COMMAND)) {
			pendingText = null;
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		String self = minecraft.player == null ? "" : minecraft.player.getGameProfile().name();
		boolean outgoing = type.is(ChatType.MSG_COMMAND_OUTGOING) || type.is(ChatType.TEAM_MSG_COMMAND_OUTGOING);
		// Le pseudo tel que le serveur l'habille (tag d'équipe, couleurs) : on le garde tel quel.
		Component styled = outgoing && minecraft.player != null ? minecraft.player.getDisplayName() : bound.name();
		// Le vrai pseudo, sans tag, pour répondre en /msg.
		String plain = outgoing ? self : senderName != null && !senderName.isBlank() ? senderName : styled.getString();
		boolean mine = plain.equals(self);
		boolean colored = hasColor(styled);
		int fallback = mine ? 0xFFB000 : type.is(ChatType.SAY_COMMAND) ? 0xFFD166 : colorOf(plain);
		String where = channel.equals(GENERAL) ? "Général"
			: channel.equals(GROUP) ? "Groupe"
			: outgoing ? "Message privé à " + channel.substring(PRIVATE.length()) : "Message privé";
		String time = java.time.LocalTime.now().withNano(0).withSecond(0).toString();
		Component hover = Component.literal(plain).withColor(fallback).append(Component.literal("\n" + where + " · " + time).withColor(0xA0A8B4));
		Component pseudo = styled.copy().withStyle(style -> {
			Style next = style.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(hover))
				.withClickEvent(mine ? null : new net.minecraft.network.chat.ClickEvent.SuggestCommand("/msg " + plain + " "));
			return colored ? next : next.withColor(fallback);
		});
		pendingText = Component.empty().append(pseudo).append(Component.literal("  "))
			.append(content.copy().withStyle(style -> style.getColor() == null ? style.withColor(0xFFEDEFF3) : style));
	}

	/** Le serveur a-t-il déjà colorié ce pseudo (couleur d'équipe, tag de rang) ? */
	private static boolean hasColor(Component component) {
		if (component.getStyle().getColor() != null) {
			return true;
		}
		for (Component part : component.getSiblings()) {
			if (hasColor(part)) {
				return true;
			}
		}
		if (component.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable) {
			for (Object arg : translatable.getArgs()) {
				if (arg instanceof Component inner && hasColor(inner)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Le texte seul d'un message non signé : Minecraft l'habille avec une phrase
	 * (« %s chuchote : %s ») dont le texte est le dernier morceau.
	 */
	public static @Nullable Component contentOf(Component decorated) {
		if (decorated.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable) {
			Object[] args = translatable.getArgs();
			if (args.length >= 2) {
				Object last = args[args.length - 1];
				return last instanceof Component component ? component : Component.literal(String.valueOf(last));
			}
		}
		return null;
	}

	/** Une couleur fixe tirée du pseudo, pour les joueurs que le serveur ne colorie pas. */
	private static int colorOf(String name) {
		return NAME_COLORS[Math.floorMod(name.toLowerCase(java.util.Locale.ROOT).hashCode(), NAME_COLORS.length)];
	}

	/** Le texte reformaté, s'il y en a un pour ce message. */
	public static Component text(Component original) {
		Component text = pendingText;
		pendingText = null;
		return text == null ? original : text;
	}

	/** Un message arrive : on retient son onglet pour l'étiqueter, et on compte les non-lus. */
	public static void receive(String channel, boolean tagged) {
		if (tagged) {
			pending = channel;
		}
		if (channel.startsWith(PRIVATE) && !privates.contains(channel)) {
			privates.add(channel);
		}
		if (!channel.equals(active)) {
			unread.merge(channel, 1, Integer::sum);
		}
	}

	/** L'étiquette posée sur le message : une barre de couleur, et l'onglet caché dans le nom de journal. */
	public static @Nullable GuiMessageTag tag(@Nullable GuiMessageTag original) {
		String channel = pending;
		pending = null;
		if (channel == null || channel.equals(GENERAL)) {
			return original;
		}
		boolean group = channel.equals(GROUP);
		Component text = Component.literal(group ? "Groupe" : "Message privé · " + channel.substring(PRIVATE.length()));
		return new GuiMessageTag(group ? GROUP_COLOR : PRIVATE_COLOR, null, text, LOG_PREFIX + channel);
	}

	public static String channelOf(GuiMessage message) {
		GuiMessageTag tag = message.tag();
		if (tag != null && tag.logTag() != null && tag.logTag().startsWith(LOG_PREFIX)) {
			return tag.logTag().substring(LOG_PREFIX.length());
		}
		return GENERAL;
	}

	/**
	 * Seulement les messages de l'onglet choisi, chat ouvert comme fermé.
	 * Le Général ne montre donc jamais les messages privés ni ceux du groupe.
	 */
	public static boolean visible(GuiMessage message) {
		return channelOf(message).equals(active);
	}

	private static void refresh() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gui != null) {
			minecraft.gui.hud.getChat().setVisibleMessageFilter(ChatTabs::visible);
		}
	}

	// ---------------------------------------------------------------- onglets

	public static List<Tab> tabs() {
		List<Tab> tabs = new ArrayList<>();
		tabs.add(new Tab(GENERAL, "Général", 0, false));
		Minecraft minecraft = Minecraft.getInstance();
		PlayerTeam team = minecraft.player == null ? null : minecraft.player.getTeam();
		if (team != null || unread.containsKey(GROUP)) {
			String name = team == null ? "Groupe" : team.getDisplayName().getString();
			if (name.isBlank() || name.startsWith("sc_") || name.length() > 16) {
				name = "Groupe";
			}
			tabs.add(new Tab(GROUP, name, GROUP_COLOR, false));
		}
		for (String id : privates) {
			tabs.add(new Tab(id, id.substring(PRIVATE.length()), PRIVATE_COLOR, true));
		}
		return tabs;
	}

	public static String active() {
		return active;
	}

	public static int unread(String id) {
		return unread.getOrDefault(id, 0);
	}

	public static void select(String id) {
		active = id;
		unread.remove(id);
		refresh();
		hint();
	}

	public static void openPrivate(String name) {
		String id = PRIVATE + name;
		if (!privates.contains(id)) {
			privates.add(id);
		}
		select(id);
	}

	public static void close(String id) {
		privates.remove(id);
		unread.remove(id);
		if (active.equals(id)) {
			active = GENERAL;
		}
		refresh();
		hint();
	}

	public static void opened(ChatScreen chat) {
		screen = new WeakReference<>(chat);
		open = true;
		if (active.equals(GROUP) && tabs().stream().noneMatch(tab -> tab.id().equals(GROUP))) {
			active = GENERAL;
		}
		unread.remove(active);
		refresh();
		hint();
	}

	public static void closed() {
		open = false;
		hits.clear();
		refresh();
	}

	public static void reset() {
		privates.clear();
		unread.clear();
		active = GENERAL;
		pending = null;
		open = false;
		// Le filtre doit être en place dès l'arrivée dans le monde, avant le premier message.
		refresh();
	}

	/** Le texte gris dans la barre de saisie, pour savoir à qui on écrit. */
	private static void hint() {
		ChatScreen chat = screen.get();
		if (chat == null) {
			return;
		}
		Component hint = active.equals(GENERAL) ? Component.empty()
			: active.equals(GROUP) ? Component.literal("Message au groupe…")
			: Component.literal("Message privé à " + active.substring(PRIVATE.length()) + "…");
		((ChatScreenAccessor) chat).spacechat$input().setHint(hint);
	}

	// ---------------------------------------------------------------- envoi

	/** Un message tapé dans l'onglet Groupe ou dans une conversation part au bon endroit. */
	public static boolean send(ChatScreen chat, String typed, boolean addToHistory) {
		String message = chat.normalizeChatMessage(typed);
		if (message.isEmpty() || message.startsWith("/") || active.equals(GENERAL)) {
			return false;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return false;
		}
		if (addToHistory) {
			minecraft.gui.hud.getChat().addRecentChat(message);
		}
		String command = active.equals(GROUP) ? "teammsg " + message : "msg " + active.substring(PRIVATE.length()) + " " + message;
		minecraft.player.connection.sendCommand(command);
		return true;
	}

	// ---------------------------------------------------------------- dessin

	public static void render(GuiGraphicsExtractor graphics, Screen chat, int mouseX, int mouseY) {
		Minecraft minecraft = Minecraft.getInstance();
		Font font = minecraft.font;
		// Juste au-dessus des messages affichés (le chat grandit avec le nombre de lignes).
		double scale = minecraft.options.chatScale().get();
		ChatComponent component = minecraft.gui.hud.getChat();
		int lines = Math.min(((fr.spacechat.mixin.ChatComponentInvoker) component).spacechat$shown().size(), component.getLinesPerPage());
		double lineHeight = 9.0 * (minecraft.options.chatLineSpacing().get() + 1.0);
		int messagesTop = chat.height - 40 - (int) Math.ceil(lines * lineHeight * scale);
		int y = Math.max(2, messagesTop - 16);
		int x = 2;
		hits.clear();
		for (Tab tab : tabs()) {
			int count = unread(tab.id());
			String badge = count > 99 ? "99+" : String.valueOf(count);
			int labelWidth = font.width(tab.label());
			int width = 10 + labelWidth + (count > 0 ? font.width(badge) + 8 : 0) + (tab.closable() ? 11 : 0);
			int height = 14;
			boolean selected = tab.id().equals(active);
			boolean hover = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
			graphics.fill(x, y, x + width, y + height, selected ? 0xF2232A34 : hover ? 0xE02A313C : 0xC0121519);
			graphics.fill(x, y + height - 1, x + width, y + height, selected ? AMBER : 0xFF3A414C);
			if (tab.color() != 0) {
				graphics.fill(x, y, x + 2, y + height - 1, 0xFF000000 | tab.color());
			}
			graphics.text(font, tab.label(), x + 6, y + 3, selected ? 0xFFFFFFFF : 0xFFB4BBC6, false);
			int cursor = x + 6 + labelWidth + 4;
			if (count > 0) {
				int badgeWidth = font.width(badge) + 4;
				graphics.fill(cursor, y + 2, cursor + badgeWidth, y + 11, 0xFFD94848);
				graphics.text(font, badge, cursor + 2, y + 3, 0xFFFFFFFF, false);
				cursor += badgeWidth + 4;
			}
			if (tab.closable()) {
				boolean overClose = mouseX >= cursor - 1 && mouseX < cursor + 8 && mouseY >= y && mouseY < y + height;
				graphics.text(font, "×", cursor, y + 3, overClose ? 0xFFFF6B6B : 0xFF8A93A3, false);
				hits.add(new Hit(tab.id(), cursor - 1, y, 9, height, true));
			}
			hits.add(new Hit(tab.id(), x, y, width, height, false));
			x += width + 2;
		}
	}

	/** La place d'un onglet (ou de sa croix) à l'écran, en coordonnées d'interface : x, y, largeur, hauteur. */
	public static int @Nullable [] bounds(String id, boolean close) {
		for (Hit hit : hits) {
			if (hit.id().equals(id) && hit.close() == close) {
				return new int[] {hit.x(), hit.y(), hit.w(), hit.h()};
			}
		}
		return null;
	}

	/** true si le clic était sur un onglet. */
	public static boolean click(MouseButtonEvent event) {
		if (event.button() != 0) {
			return false;
		}
		for (Hit hit : hits) {
			if (hit.contains(event.x(), event.y())) {
				if (hit.close()) {
					close(hit.id());
				} else {
					select(hit.id());
				}
				return true;
			}
		}
		return false;
	}
}
