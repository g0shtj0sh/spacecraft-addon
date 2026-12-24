package fr.spacebounty.client;

import com.spacecraft.client.logic.LogicUi;
import fr.spacebounty.BountyPayloads.Act;
import fr.spacebounty.BountyPayloads.Board;
import fr.spacebounty.BountyPayloads.Do;
import fr.spacebounty.BountyPayloads.Row;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Le tableau des primes : la liste à gauche, la fiche avec l'hologramme à droite. */
public final class BountyScreen extends Screen {
	private static final int LINE = 27;

	/** Une zone cliquable de l'image affichée. */
	private record Spot(String key, int x, int y, int w, int h, Runnable action) {
		boolean has(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private record Person(UUID id, String name, @Nullable Row row) {
	}

	private enum Style { PRIMARY, PLAIN, DANGER }

	private final List<Spot> spots = new ArrayList<>();
	private final List<Do> outbox = new ArrayList<>();
	private Board board;
	private boolean posting, byTime, dragging;
	private @Nullable UUID chosen;
	private double scroll, scrollGoal;
	private float yaw = -25;
	private long frame, turnAt, toastAt, armedAt, waitingAt, sentAt, refreshAt = Util.getMillis();
	private String toast = "", armed = "";
	private boolean toastGood;
	private EditBox amount, search;
	private Model.Simple wide, slim;
	private int x0, y0, w, h, listW;

	public BountyScreen(Board board) {
		super(Draw.tr("title"));
		this.board = board;
	}

	void update(Board next) {
		board = next;
		if (next.message().isEmpty()) {
			return;
		}
		waitingAt = 0;
		if (next.good() && next.message().equals("posted")) {
			UUID wanted = chosen;
			mode(false);
			chosen = wanted;
			amount.setValue("");
		}
		toast = next.message();
		toastGood = next.good();
		toastAt = Util.getMillis();
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 420);
		h = Math.min(height - 16, 244);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		listW = w * 54 / 100;
		String typed = amount == null ? "" : amount.getValue(), looked = search == null ? "" : search.getValue();
		amount = box(x0 + listW + 14, y0 + h - 90, w - listW - 42, typed, 12);
		amount.setHint(Draw.tr("amount"));
		amount.setResponder(s -> {
			String digits = s.replaceAll("\\D", "");
			if (!digits.equals(s)) {
				amount.setValue(digits);
			}
		});
		search = box(x0 + 14, y0 + 42, listW - 92, looked, 16);
		search.setHint(Draw.tr("search"));
		search.setResponder(s -> scrollGoal = 0);
		wide = new Model.Simple(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER), Holo.BLUE::of);
		slim = new Model.Simple(minecraft.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), Holo.BLUE::of);
	}

	private EditBox box(int x, int y, int width, String value, int max) {
		EditBox box = new EditBox(font, x, y, width, 10, Component.empty());
		box.setMaxLength(max);
		box.setValue(value);
		box.setBordered(false);
		box.setTextShadow(false);
		box.setTextColor(LogicUi.TEXT);
		return addRenderableWidget(box);
	}

	// ---------- Données ----------

	private List<Person> people() {
		List<Person> people = new ArrayList<>();
		if (posting) {
			for (var info : minecraft.getConnection().getOnlinePlayers()) {
				UUID id = info.getProfile().id();
				if (!id.equals(minecraft.player.getUUID())) {
					people.add(new Person(id, info.getProfile().name(), row(id)));
				}
			}
			people.sort(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER));
		} else {
			board.rows().forEach(r -> people.add(new Person(r.target(), r.name(), r)));
			// Ce qui me concerne d'abord, puis le tri choisi.
			Comparator<Person> order = Comparator.comparingInt(p -> (p.row.mine() & 3) != 0 ? 0 : 1);
			people.sort(byTime ? order.thenComparingInt(p -> p.row.hoursLeft()) : order.thenComparing(p -> p.row.reward(), Comparator.reverseOrder()));
		}
		String wanted = search.getValue().strip().toLowerCase(Locale.ROOT);
		people.removeIf(p -> !p.name.toLowerCase(Locale.ROOT).contains(wanted));
		return people;
	}

	private @Nullable Row row(UUID target) {
		return board.rows().stream().filter(r -> r.target().equals(target)).findFirst().orElse(null);
	}

	private long typed() {
		return amount.getValue().isEmpty() ? 0 : Long.parseLong(amount.getValue());
	}

	private String money(long value) {
		return Draw.money(value, board.currency());
	}

	private static Component time(Row r) {
		int hours = r.hoursLeft();
		return hours >= 24 ? Draw.tr("days", hours / 24, hours % 24) : hours > 0 ? Draw.tr("hours", hours) : Draw.tr("soon");
	}

	private void send(Act act, UUID subject, long value) {
		waitingAt = Util.getMillis();
		outbox.add(new Do(act, subject, value));
	}

	@Override
	public void tick() {
		long now = Util.getMillis();
		if (outbox.isEmpty() && now - refreshAt > 10_000) {
			outbox.add(new Do(Act.REFRESH, minecraft.player.getUUID(), 0));
		}
		// Le serveur ignore deux demandes trop rapprochées : on les espace.
		if (!outbox.isEmpty() && now - sentAt > 300) {
			ClientPlayNetworking.send(outbox.removeFirst());
			sentAt = refreshAt = now;
		}
	}

	private void mode(boolean post) {
		posting = post;
		chosen = null;
		scroll = scrollGoal = 0;
		search.setValue("");
		armed = toast = "";
	}

	/** Montre quelqu'un, de face. */
	private void choose(UUID id) {
		chosen = id;
		armed = "";
		yaw = -25;
		turnAt = Util.getMillis() + 1500;
	}

	// ---------- Dessin ----------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractBackground(g, mouseX, mouseY, a);
		g.fill(0, 0, width, height, 0x70080A0D);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		long now = Util.getMillis();
		float seconds = frame == 0 ? 0 : Math.min(0.1F, (now - frame) / 1000F);
		frame = now;
		scroll += (scrollGoal - scroll) * Math.min(1, seconds * 18);
		if (!dragging && now > turnAt) {
			yaw += seconds * 28;
		}
		if (now - armedAt > 3000) {
			armed = "";
		}
		spots.clear();
		LogicUi.panel(g, x0, y0, w, h);
		LogicUi.header(g, x0, y0, w);
		Draw.image(g, "target", x0 + 6, y0 + 4, 10, 10, 64, 64, LogicUi.AMBER);
		g.text(font, title, x0 + 20, y0 + 5, LogicUi.AMBER, false);
		Component balance = board.balance() < 0 ? Draw.tr("nobalance") : Draw.tr("balance", money(board.balance()));
		g.text(font, balance, x0 + w - 8 - font.width(balance), y0 + 5, board.balance() < 0 ? LogicUi.BAD : LogicUi.TEXT, false);

		int half = (listW - 10) / 2;
		tab(g, x0 + 8, half, "list", !posting, mouseX, mouseY, () -> mode(false));
		tab(g, x0 + 10 + half, half, "post", posting, mouseX, mouseY, () -> mode(true));
		int searchW = posting ? listW : listW - 76;
		LogicUi.well(g, x0 + 8, y0 + 38, searchW, 14);
		search.setWidth(searchW - 12);
		if (!posting) {
			button(g, "sort", x0 + listW - 63, y0 + 38, 71, 14, Draw.tr(byTime ? "sort.time" : "sort.reward"), Style.PLAIN, true, mouseX, mouseY, () -> byTime = !byTime);
		}
		List<Person> people = people();
		if (people.stream().noneMatch(p -> p.id.equals(chosen))) {
			chosen = people.isEmpty() ? null : people.getFirst().id;
		}
		list(g, people, mouseX, mouseY);
		card(g, people.stream().filter(p -> p.id.equals(chosen)).findFirst().orElse(null), mouseX, mouseY);
		if (!toast.isEmpty()) {
			float show = Math.clamp((4500 - (now - toastAt)) / 400F, 0F, 1F);
			if (show <= 0.03F) {
				toast = "";
			} else {
				int color = Draw.fade(toastGood ? LogicUi.GOOD : LogicUi.BAD, show);
				g.fill(x0 + 8, y0 + h - 15, x0 + 10, y0 + h - 5, color);
				g.text(font, LogicUi.trim(font, Draw.tr("msg." + toast).getString(), w - 24), x0 + 14, y0 + h - 14, color, false);
			}
		}
		super.extractRenderState(g, mouseX, mouseY, a);
	}

	private void list(GuiGraphicsExtractor g, List<Person> people, int mouseX, int mouseY) {
		int x = x0 + 8, top = y0 + 56, bottom = y0 + h - 20, seen = bottom - top - 2, all = people.size() * LINE;
		scrollGoal = Math.clamp(scrollGoal, 0, Math.max(0, all - seen));
		boolean bar = all > seen;
		int rw = listW - (bar ? 7 : 2);
		LogicUi.well(g, x, top, listW, bottom - top);
		if (people.isEmpty()) {
			int cx = x + listW / 2, cy = (top + bottom) / 2;
			boolean filtered = !search.getValue().isBlank();
			Draw.image(g, "target", cx - 16, cy - 32, 32, 32, 64, 64, LogicUi.EDGE_LIGHT);
			g.centeredText(font, Draw.tr(filtered ? "nomatch" : posting ? "nobody" : "empty"), cx, cy + 8, LogicUi.TEXT_DIM);
			if (!filtered && !posting) {
				g.centeredText(font, Draw.tr("empty.hint"), cx, cy + 20, LogicUi.EDGE_LIGHT);
			}
			return;
		}
		g.enableScissor(x + 1, top + 1, x + listW - 1, bottom - 1);
		for (int i = 0; i < people.size(); i++) {
			Person p = people.get(i);
			int rx = x + 1, y = top + 1 + i * LINE - (int) Math.round(scroll);
			if (y + LINE <= top || y >= bottom) {
				continue;
			}
			int cut = Math.max(y, top + 1);
			spots.add(new Spot("row:" + p.name, rx, cut, rw, Math.min(y + LINE, bottom - 1) - cut, () -> choose(p.id)));
			boolean on = p.id.equals(chosen), hover = spots.getLast().has(mouseX, mouseY);
			g.fill(rx, y, rx + rw, y + LINE - 1, on ? 0xFF3A3426 : hover ? 0xFF30363E : 0xFF262B31);
			if (on) {
				g.fill(rx, y, rx + 2, y + LINE - 1, LogicUi.AMBER);
			}
			Row r = p.row;
			boolean online = posting || r != null && r.online();
			Draw.face(g, p.id, rx + 7, y + 5, 16, on ? LogicUi.AMBER : LogicUi.EDGE_LIGHT);
			// Pastille : verte si la cible est connectée.
			g.fill(rx + 19, y + 17, rx + 25, y + 23, 0xFF17191D);
			g.fill(rx + 20, y + 18, rx + 24, y + 22, online ? LogicUi.GOOD : 0xFF5E656E);
			int right = rx + rw - 6, tx = rx + 30;
			if (r != null) {
				String price = money(r.reward());
				g.text(font, price, right - font.width(price), y + 5, LogicUi.AMBER, false);
				Component left = time(r);
				g.text(font, left, right - font.width(left), y + 15, r.hoursLeft() < 24 ? LogicUi.BAD : LogicUi.TEXT_DIM, false);
				right -= Math.max(font.width(price), font.width(left)) + 6;
				state(g, r, tx, y + 15, right - tx);
			}
			g.text(font, LogicUi.trim(font, p.name, right - tx), tx, y + (r == null ? 9 : 5), LogicUi.TEXT, false);
		}
		g.disableScissor();
		if (bar) {
			int track = seen, thumb = Math.max(14, track * seen / all), ty = top + 1 + (int) ((track - thumb) * scroll / (all - seen)), bx = x + listW - 5;
			g.fill(bx, top + 1, bx + 4, bottom - 1, 0xFF1B1E22);
			g.fill(bx, ty, bx + 4, ty + thumb, LogicUi.EDGE_LIGHT);
		}
	}

	private void state(GuiGraphicsExtractor g, Row r, int x, int y, int room) {
		boolean me = r.target().equals(minecraft.player.getUUID());
		String key = (r.mine() & 2) != 0 && r.killed() ? "minetag" : (r.mine() & 1) != 0 && !r.killed() ? "minehunt" : me ? "onyou" : r.killed() ? "dead" : r.taken() ? "taken" : (r.mine() & 4) != 0 ? "mineposted" : "open";
		int color = switch (key) {
			case "minetag", "open" -> LogicUi.GOOD;
			case "minehunt" -> Draw.HOLO;
			case "onyou" -> LogicUi.BAD;
			default -> LogicUi.TEXT_DIM;
		};
		g.text(font, LogicUi.trim(font, Draw.tr(key).getString(), room), x, y, color, false);
	}

	/** La fiche de droite : l'hologramme, puis les chiffres et les boutons. */
	private void card(GuiGraphicsExtractor g, @Nullable Person p, int mouseX, int mouseY) {
		int x = x0 + listW + 14, right = x0 + w - 8, cw = right - x, top = y0 + 22, end = y0 + h - 20, mid = x + cw / 2;
		int stage = end - (posting ? 78 : 72);
		amount.visible = posting && p != null;
		LogicUi.well(g, x, top, cw, stage - top);
		g.fillGradient(x + 1, (top + stage) / 2, right - 1, stage - 1, 0x0054B9FF, 0x2254B9FF);
		Draw.corners(g, x + 4, top + 4, right - 4, stage - 4, LogicUi.EDGE_LIGHT);
		int floor = stage - 17;
		Draw.image(g, "stage", mid - 36, floor - 9, 72, 18, 96, 24, 0xFFFFFFFF);
		if (p == null) {
			g.centeredText(font, LogicUi.trim(font, Draw.tr("pick").getString(), cw - 8), mid, (top + stage) / 2 - 12, LogicUi.TEXT_DIM);
			return;
		}
		// Le faisceau s'évase et s'éteint vers le haut.
		int rise = floor - top - 18;
		for (int i = 0; i < rise; i++) {
			int spread = 20 + i * 18 / rise;
			g.fill(mid - spread, floor - i - 1, mid + spread, floor - i, (int) (0x30 * (1 - (float) i / rise)) << 24 | 0x54B9FF);
		}
		PlayerSkin skin = Skins.of(p.id);
		g.skin(skin.model() == PlayerModelType.SLIM ? slim : wide, skin.body().texturePath(), 0.97F * (rise + 1) / 2.125F, -6, yaw, -1.0625F, x + 4, floor - rise, right - 4, floor + 1);
		spots.add(new Spot("stage", x, top, cw, stage - top, () -> dragging = true));
		String name = LogicUi.trim(font, p.name, cw - 20);
		int nw = font.width(name) / 2 + 4;
		g.fill(mid - nw, top + 3, mid + nw, top + 14, 0xE017191D);
		g.centeredText(font, name, mid, top + 5, LogicUi.TEXT);
		if (posting) {
			post(g, p, x, stage + 5, cw, mouseX, mouseY);
		} else {
			wanted(g, p.row, x, stage + 5, cw, mouseX, mouseY);
		}
	}

	private void wanted(GuiGraphicsExtractor g, Row r, int x, int y, int cw, int mouseX, int mouseY) {
		String reward = money(r.reward());
		float scale = Math.min(2, (float) cw / font.width(reward));
		Draw.scaled(g, font, reward, Math.round(x + (cw - font.width(reward) * scale) / 2), y + 1, scale, LogicUi.AMBER);
		pair(g, x, y + 20, cw, "left", time(r).getString(), r.hoursLeft() < 24 ? LogicUi.BAD : LogicUi.TEXT);
		pair(g, x, y + 31, cw, "target", Draw.tr(r.online() ? "online" : "offline").getString(), r.online() ? LogicUi.GOOD : LogicUi.TEXT_DIM);
		int by = y + 49;
		boolean me = r.target().equals(minecraft.player.getUUID());
		if ((r.mine() & 2) != 0 && r.killed()) {
			button(g, "redeem", x, by, cw, 17, Draw.tr("redeem"), Style.PRIMARY, true, mouseX, mouseY, () -> send(Act.REDEEM, r.id(), 0));
		} else if ((r.mine() & 1) != 0 && !r.killed()) {
			if (armed.equals("abandon")) {
				armed(g, "abandon", x, by, cw, Draw.tr("confirm.abandon"), Style.DANGER, mouseX, mouseY, () -> send(Act.ABANDON, r.id(), 0));
			} else {
				int left = cw * 57 / 100;
				button(g, "tracker", x, by, left, 17, Draw.tr("tracker"), Style.PLAIN, true, mouseX, mouseY, () -> send(Act.TRACKER, r.id(), 0));
				armed(g, "abandon", x + left + 4, by, cw - left - 4, Draw.tr("abandon"), Style.DANGER, mouseX, mouseY, () -> {
				});
			}
		} else if (r.killed() || r.taken()) {
			button(g, "none", x, by, cw, 17, Draw.tr(r.killed() ? "dead" : "taken"), Style.PLAIN, false, mouseX, mouseY, () -> {
			});
		} else if ((r.mine() & 4) != 0) {
			armed(g, "cancel", x, by, cw, Draw.tr(armed.equals("cancel") ? "confirm.cancel" : "cancel"), Style.DANGER, mouseX, mouseY, () -> send(Act.CANCEL, r.id(), 0));
		} else {
			boolean busy = board.rows().stream().anyMatch(o -> (o.mine() & 1) != 0 && !o.killed());
			button(g, "accept", x, by, cw, 17, Draw.tr(me ? "onyou" : busy ? "nohunt" : "accept"), Style.PRIMARY, !me && !busy, mouseX, mouseY, () -> send(Act.ACCEPT, r.id(), 0));
		}
	}

	private void post(GuiGraphicsExtractor g, Person p, int x, int y, int cw, int mouseX, int mouseY) {
		LogicUi.well(g, x, y, cw, 15);
		amount.setX(x + 6);
		amount.setY(y + 4);
		amount.setWidth(cw - 24);
		g.text(font, board.currency(), x + cw - 6 - font.width(board.currency()), y + 4, LogicUi.AMBER, false);
		long[] steps = {100, 1000, 10_000};
		int sw = (cw - 6) / 3;
		for (int i = 0; i < 3; i++) {
			long step = steps[i];
			button(g, "plus" + step, x + i * (sw + 3), y + 18, i == 2 ? cw - 2 * (sw + 3) : sw, 12, Component.literal(step == 100 ? "+100" : step == 1000 ? "+1 000" : "+10 000"), Style.PLAIN, true, mouseX, mouseY,
				() -> amount.setValue(Long.toString(Math.min(999_999_999_999L, typed() + step))));
		}
		long value = typed(), tax = value * board.tax() / 100;
		pair(g, x, y + 34, cw, "gets", value == 0 ? "-" : money(value - tax), value == 0 ? LogicUi.TEXT_DIM : LogicUi.AMBER);
		g.text(font, Draw.tr("tax", board.tax()), x, y + 45, LogicUi.TEXT_DIM, false);
		String off = value == 0 ? "-" : money(tax);
		g.text(font, off, x + cw - font.width(off), y + 45, LogicUi.TEXT_DIM, false);
		Component refused = p.row != null ? Draw.tr("already") : value == 0 ? Draw.tr("enter") : value < board.minimum() ? Draw.tr("tooless", money(board.minimum())) : board.balance() < 0 ? Draw.tr("nobalance") : value > board.balance() ? Draw.tr("poor") : null;
		if (refused != null) {
			button(g, "none", x, y + 57, cw, 16, refused, Style.PRIMARY, false, mouseX, mouseY, () -> {
			});
		} else {
			armed(g, "confirm", x, y + 57, cw, Draw.tr(armed.equals("confirm") ? "confirm.post" : "confirm", money(value)), Style.PRIMARY, mouseX, mouseY, () -> send(Act.POST, p.id, typed()));
		}
	}

	private void pair(GuiGraphicsExtractor g, int x, int y, int w, String key, String value, int color) {
		g.text(font, LogicUi.trim(font, Draw.tr(key).getString(), w - font.width(value) - 4), x, y, LogicUi.TEXT_DIM, false);
		g.text(font, value, x + w - font.width(value), y, color, false);
	}

	/** Un bouton qui demande un second clic. */
	private void armed(GuiGraphicsExtractor g, String key, int x, int y, int w, Component label, Style style, int mouseX, int mouseY, Runnable action) {
		button(g, key, x, y, w, 17, label, style, true, mouseX, mouseY, () -> {
			if (armed.equals(key)) {
				armed = "";
				action.run();
			} else {
				armed = key;
				armedAt = Util.getMillis();
			}
		});
	}

	private void button(GuiGraphicsExtractor g, String key, int x, int y, int w, int h, Component label, Style style, boolean enabled, int mouseX, int mouseY, Runnable action) {
		boolean busy = waitingAt != 0 && Util.getMillis() - waitingAt < 2000 && h > 14, live = enabled && !busy;
		Spot spot = new Spot(key, x, y, w, h, action);
		boolean hover = live && spot.has(mouseX, mouseY), sure = armed.equals(key);
		int fill, edge, ink;
		if (!live) {
			fill = 0xFF25292F;
			edge = 0xFF3A4048;
			ink = 0xFF7E8792;
		} else if (style == Style.PRIMARY) {
			fill = hover ? 0xFFFFC64A : LogicUi.AMBER;
			edge = hover ? 0xFFFFE2A0 : 0xFFB67C00;
			ink = Draw.INK;
		} else if (style == Style.DANGER && (hover || sure)) {
			fill = sure ? 0xFF7A2A20 : 0xFF45241F;
			edge = LogicUi.BAD;
			ink = 0xFFFFD9D2;
		} else {
			fill = hover ? 0xFF3B424B : 0xFF2B3036;
			edge = hover ? LogicUi.AMBER : LogicUi.EDGE_LIGHT;
			ink = LogicUi.TEXT;
		}
		g.fill(x, y, x + w, y + h, edge);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
		String text = LogicUi.trim(font, busy && enabled ? "..." : label.getString(), w - 6);
		g.text(font, text, x + (w - font.width(text)) / 2, y + (h - 7) / 2, ink, false);
		if (live) {
			spots.add(spot);
		}
	}

	private void tab(GuiGraphicsExtractor g, int x, int w, String key, boolean active, int mouseX, int mouseY, Runnable action) {
		LogicUi.tab(g, font, x, y0 + 22, w, Draw.tr(key), active, mouseX, mouseY);
		spots.add(new Spot("tab:" + key, x, y0 + 22, w, 12, action));
	}

	// ---------- Souris et clavier ----------

	/** Où se trouve un bouton à l'écran, pour les tests. */
	public int @Nullable [] find(String key) {
		return spots.stream().filter(s -> s.key.equals(key)).findFirst().map(s -> new int[] {s.x + s.w / 2, s.y + s.h / 2}).orElse(null);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() == 0) {
			for (Spot spot : List.copyOf(spots)) {
				if (spot.has(event.x(), event.y())) {
					setFocused(null);
					if (!spot.key.equals("stage")) {
						minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
					}
					spot.action.run();
					return true;
				}
			}
		}
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		setFocused(null);
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			yaw += (float) dx * 1.6F;
			turnAt = Util.getMillis() + 2500;
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		scrollGoal -= dy * LINE;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int step = event.key() == GLFW.GLFW_KEY_DOWN ? 1 : event.key() == GLFW.GLFW_KEY_UP ? -1 : 0;
		if (step != 0) {
			List<Person> people = people();
			int at = 0;
			while (at < people.size() && !people.get(at).id.equals(chosen)) {
				at++;
			}
			if (!people.isEmpty()) {
				int next = Math.clamp(at + step, 0, people.size() - 1), seen = h - 78;
				choose(people.get(next).id);
				scrollGoal = Math.clamp(scrollGoal, (next + 1) * LINE - seen, next * LINE);
			}
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}
}
