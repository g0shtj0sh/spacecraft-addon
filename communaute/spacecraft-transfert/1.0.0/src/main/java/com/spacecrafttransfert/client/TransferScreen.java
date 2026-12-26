// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert.client;

import com.spacecrafttransfert.Texts;
import com.spacecrafttransfert.TransferMenu.Action;
import com.spacecrafttransfert.TransferPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

/** L'écran ouvert par /transfert : ses vaisseaux, à qui les donner, et les propositions reçues. Chaque clic est une demande au serveur. */
final class TransferScreen extends Screen {
	private static final int INK = 0xFFE6ECF8, DIM = 0xFF8D9AB8, PANEL = 0xF20B0F1B, FIELD = 0xFF151B2C, EDGE = 0xFF2C3754, HOT = 0xFF263253;
	private static final int GOOD = 0xFF7BE08A, BAD = 0xFFFF7A6B, GOLD = 0xFFF2C063, ACCENT = 0xFF6FC3FF;
	private static final int ROW = 24, NAME_ROW = 15;
	private static final UUID NONE = new UUID(0L, 0L);

	private record Zone(int x, int y, int w, int h, Runnable click) {
	}

	private final List<Zone> zones = new ArrayList<>();
	private TransferPayloads.State state;
	private Component note = Component.empty();
	private boolean good = true;
	private int noted, ticks, left, top, w, h, split, shipScroll, playerScroll;
	private boolean inbox;
	private UUID ship = NONE;
	private String player = "";
	private Component tip;

	private TransferScreen(TransferPayloads.State state) {
		super(Texts.of("title"));
		this.state = state;
		inbox = !state.received().isEmpty();
	}

	static void listen() {
		ClientPlayNetworking.registerGlobalReceiver(TransferPayloads.State.TYPE, (p, context) -> context.client().execute(() -> receive(context.client(), p)));
	}

	private static void receive(Minecraft mc, TransferPayloads.State p) {
		if (mc.gui.screen() instanceof TransferScreen open) {
			open.state = p;
			if (!p.note().getString().isEmpty()) {
				open.note = p.note();
				open.good = p.good();
				open.noted = 160;
			}
		} else if (p.open()) {
			mc.gui.setScreen(new TransferScreen(p));
		}
	}

	private void ask(Action action, UUID ship, String player, int offer) {
		ClientPlayNetworking.send(new TransferPayloads.Ask(action.ordinal(), ship, player, offer));
	}

	@Override
	protected void init() {
		w = Math.min(380, width - 12);
		h = Math.min(220, height - 12);
		left = (width - w) / 2;
		top = (height - h) / 2;
		split = left + w * 3 / 5;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		noted = Math.max(0, noted - 1);
		if (++ticks % 20 == 0) {
			ask(Action.REFRESH, NONE, "", 0);
		}
	}

	// ------------------------------------------------------------------ dessin

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
		super.extractRenderState(g, mx, my, partial);
		zones.clear();
		tip = null;
		g.fill(left - 1, top - 1, left + w + 1, top + h + 1, EDGE);
		g.fill(left, top, left + w, top + h, PANEL);
		g.fill(left, top, left + w, top + 22, 0xFF11172A);
		g.fill(left, top + 21, left + w, top + 22, ACCENT);
		g.text(font, title.copy().withStyle(s -> s.withBold(true)), left + 9, top + 7, INK, false);
		int x = tab(g, mx, my, left + w - 6, Texts.of("tab.received", state.received().size()), true);
		tab(g, mx, my, x, Texts.of("tab.ships"), false);
		if (inbox) {
			received(g, mx, my);
		} else {
			ships(g, mx, my);
			players(g, mx, my);
		}
		footer(g, mx, my);
		if (tip != null) {
			g.setTooltipForNextFrame(font, font.split(tip, 220).stream().toList(), mx, my);
		}
	}

	private int tab(GuiGraphicsExtractor g, int mx, int my, int end, Component label, boolean opens) {
		int wide = font.width(label) + 14, x = end - wide;
		boolean waiting = opens && !state.received().isEmpty();
		if (inbox == opens || inside(mx, my, x, top + 3, wide, 18)) {
			g.fill(x, top + 3, end, top + 21, inbox == opens ? 0xFF26304C : 0xFF1A2238);
		}
		g.centeredText(font, label, x + wide / 2, top + 8, inbox == opens ? ACCENT : waiting ? GOLD : INK);
		zones.add(new Zone(x, top + 3, wide, 18, () -> inbox = opens));
		return x;
	}

	private int listTop() {
		return top + 40;
	}

	private int listBottom() {
		return top + h - 26;
	}

	private void ships(GuiGraphicsExtractor g, int mx, int my) {
		int x = left + 8, wide = split - x - 6;
		g.text(font, Texts.of("list.ships"), x, top + 28, DIM, false);
		List<TransferPayloads.Ship> all = state.ships();
		if (all.isEmpty()) {
			lines(g, Texts.of("list.no_ship"), x, listTop() + 4, wide);
			return;
		}
		int shown = Math.max(1, (listBottom() - listTop()) / ROW);
		shipScroll = Math.clamp(shipScroll, 0, Math.max(0, all.size() - shown));
		for (int k = 0; k < shown && k + shipScroll < all.size(); k++) {
			TransferPayloads.Ship s = all.get(k + shipScroll);
			int y = listTop() + k * ROW;
			boolean picked = s.id().equals(ship), over = inside(mx, my, x, y, wide, ROW - 2), free = s.refusal().getString().isEmpty();
			g.fill(x, y, x + wide, y + ROW - 2, picked ? HOT : over ? 0xFF1C2540 : FIELD);
			if (picked) {
				g.fill(x, y, x + 2, y + ROW - 2, ACCENT);
			}
			g.text(font, cut(s.name(), wide - 12), x + 6, y + 3, free ? INK : DIM, false);
			Component about = s.offer() > 0 ? Texts.of("ship.offered", s.to()) : !free ? s.refusal()
				: s.distance() < 0 ? Texts.of("ship.elsewhere", s.blocks()) : Texts.of("ship.about", s.blocks(), s.distance());
			g.text(font, cut(about, wide - 12), x + 6, y + 13, s.offer() > 0 ? GOLD : free ? DIM : BAD, false);
			if (over && !free) {
				tip = s.refusal();
			}
			zones.add(new Zone(x, y, wide, ROW - 2, () -> ship = s.id()));
		}
		bar(g, split - 4, all.size(), shown, shipScroll, shown * ROW - 2);
	}

	private void players(GuiGraphicsExtractor g, int mx, int my) {
		int x = split + 4, wide = left + w - 10 - x;
		g.text(font, Texts.of("list.players"), x, top + 28, DIM, false);
		List<String> all = state.players();
		if (all.isEmpty()) {
			lines(g, Texts.of("list.no_player"), x, listTop() + 4, wide);
			return;
		}
		int shown = Math.max(1, (listBottom() - listTop()) / NAME_ROW);
		playerScroll = Math.clamp(playerScroll, 0, Math.max(0, all.size() - shown));
		for (int k = 0; k < shown && k + playerScroll < all.size(); k++) {
			String name = all.get(k + playerScroll);
			int y = listTop() + k * NAME_ROW;
			boolean picked = name.equals(player);
			g.fill(x, y, x + wide, y + NAME_ROW - 2, picked ? HOT : inside(mx, my, x, y, wide, NAME_ROW - 2) ? 0xFF1C2540 : FIELD);
			if (picked) {
				g.fill(x, y, x + 2, y + NAME_ROW - 2, ACCENT);
			}
			g.text(font, cut(Component.literal(name), wide - 10), x + 6, y + 3, INK, false);
			zones.add(new Zone(x, y, wide, NAME_ROW - 2, () -> player = name));
		}
		bar(g, left + w - 7, all.size(), shown, playerScroll, shown * NAME_ROW - 2);
	}

	private void received(GuiGraphicsExtractor g, int mx, int my) {
		int x = left + 8, wide = w - 16, y = top + 28;
		if (state.received().isEmpty()) {
			lines(g, Texts.of("list.no_offer"), x, y + 4, wide);
			return;
		}
		int yes = font.width(Texts.of("action.accept")) + 14, no = font.width(Texts.of("action.decline")) + 14, room = wide - yes - no - 18;
		for (TransferPayloads.Received r : state.received()) {
			if (y + 26 > listBottom()) {
				break;
			}
			g.fill(x, y, x + wide, y + 26, FIELD);
			g.text(font, cut(r.name(), room), x + 6, y + 4, INK, false);
			g.text(font, cut(Texts.of("received.about", r.from(), r.blocks(), r.seconds()), room), x + 6, y + 15, DIM, false);
			button(g, mx, my, x + wide - yes - no - 8, y + 5, yes, Texts.of("action.accept"), GOOD, true, () -> ask(Action.ACCEPT, NONE, "", r.id()));
			button(g, mx, my, x + wide - no - 4, y + 5, no, Texts.of("action.decline"), BAD, true, () -> ask(Action.DECLINE, NONE, "", r.id()));
			y += 29;
		}
	}

	private void footer(GuiGraphicsExtractor g, int mx, int my) {
		int y = top + h - 21, end = left + w - 6;
		g.fill(left, y - 1, left + w, y, EDGE);
		g.fill(left, y, left + w, top + h, 0xFF0E1424);
		if (!inbox) {
			TransferPayloads.Ship s = state.ships().stream().filter(one -> one.id().equals(ship)).findFirst().orElse(null);
			boolean offered = s != null && s.offer() > 0;
			Component label = Texts.of(offered ? "action.cancel" : "action.propose");
			int wide = font.width(label) + 16;
			end -= wide;
			boolean ready = offered || s != null && s.refusal().getString().isEmpty() && state.players().contains(player);
			button(g, mx, my, end, y + 3, wide, label, offered ? GOLD : GOOD, ready,
				() -> ask(offered ? Action.CANCEL : Action.PROPOSE, ship, player, offered ? s.offer() : 0));
			if (noted == 0) {
				Component hint = offered ? Texts.of("ship.offered", s.to()) : ready ? Texts.of("hint.ready", s.name(), player) : Texts.of("hint.pick");
				g.text(font, cut(hint, end - left - 16), left + 8, y + 7, DIM, false);
			}
		}
		if (noted > 0) {
			List<FormattedCharSequence> lines = font.split(note, end - left - 16);
			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				g.text(font, lines.get(i), left + 8, y + (lines.size() > 1 ? 2 + i * 9 : 7), good ? GOOD : BAD, false);
			}
		}
	}

	private void lines(GuiGraphicsExtractor g, Component text, int x, int y, int wide) {
		for (FormattedCharSequence line : font.split(text, wide)) {
			g.text(font, line, x, y, DIM, false);
			y += 10;
		}
	}

	private void bar(GuiGraphicsExtractor g, int x, int total, int shown, int scroll, int track) {
		if (total > shown) {
			int size = Math.max(12, track * shown / total), y = listTop() + (track - size) * scroll / (total - shown);
			g.fill(x, listTop(), x + 2, listTop() + track, FIELD);
			g.fill(x, y, x + 2, y + size, DIM);
		}
	}

	private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int wide, Component label, int color, boolean on, Runnable click) {
		boolean over = on && inside(mx, my, x, y, wide, 15);
		g.fill(x, y, x + wide, y + 15, over ? 0xFF3A4A78 : on ? HOT : FIELD);
		g.fill(x, y + 14, x + wide, y + 15, over ? color : EDGE);
		g.centeredText(font, label, x + wide / 2, y + 3, on ? color : 0xFF56617E);
		if (on) {
			zones.add(new Zone(x, y, wide, 15, click));
		}
	}

	private String cut(Component text, int wide) {
		String all = text.getString();
		return font.width(all) <= wide ? all : font.plainSubstrByWidth(all, wide - 6) + "…";
	}

	private static boolean inside(double mx, double my, int x, int y, int wide, int high) {
		return mx >= x && my >= y && mx < x + wide && my < y + high;
	}

	// ------------------------------------------------------------------ souris

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (event.button() == 0) {
			for (Zone z : List.copyOf(zones)) {
				if (inside(event.x(), event.y(), z.x, z.y, z.w, z.h)) {
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
					z.click.run();
					return true;
				}
			}
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (x < split) {
			shipScroll -= (int) Math.signum(dy);
		} else {
			playerScroll -= (int) Math.signum(dy);
		}
		return true;
	}
}
