package com.spacecraftcombat.client;

import com.spacecraft.client.logic.LogicUi;
import com.spacecraftcombat.client.hud.CombatHud;
import com.spacecraftcombat.control.ShipPrefs;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.CombatOptions;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.net.CommandPayload.Op;
import com.spacecraftcombat.net.DamagePayload;
import com.spacecraftcombat.net.HudPayload;
import com.spacecraftcombat.weapon.ArmState;
import com.spacecraftcombat.weapon.WeaponCore;
import com.spacecraftcombat.power.CreativeGeneratorBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Terminal de combat du poste : armes et groupes, énergie, avaries. Chaque clic n'est qu'une demande au serveur. */
public final class CombatScreen extends Screen {
	private static final int W = 380;
	private static final int H = 226;
	private static final int PAD = 6;
	private static final int ROW = 12;
	private static final int LIST_ROWS = 7;
	private static final int UNIT_ROWS = 14;
	private static final int DAMAGE_REFRESH = 20;
	private static int tab;

	private record Zone(int x, int y, int w, int h, IntConsumer click) {
	}

	private final List<Zone> zones = new ArrayList<>();
	private @Nullable Component tip;
	private EditBox rename;
	private int renaming = -1;
	private int scroll;
	private int ticks;
	private int left;
	private int top;

	public CombatScreen() {
		super(Component.translatable("gui.spacecraft_combat.title"));
	}

	public static void open(int page) {
		tab = page;
	}

	@Override
	protected void init() {
		left = (width - W) / 2;
		top = (height - H) / 2;
		rename = new EditBox(font, 0, 0, 78, 11, Component.translatable("gui.spacecraft_combat.rename"));
		rename.setMaxLength(24);
		rename.setVisible(false);
		addRenderableWidget(rename);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	@Override
	public void tick() {
		if (!CombatClientState.seated()) {
			onClose();
			return;
		}
		if (tab == 2 && ticks++ % DAMAGE_REFRESH == 0) {
			CombatClientState.send(Op.DAMAGE, 0, 0);
		}
	}

	// --- Petits éléments ------------------------------------------------------------------------------------------------------

	private static Component tr(String key, Object... args) {
		return Component.translatable("gui.spacecraft_combat." + key, args);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, Component label, boolean lit, boolean on, int mx, int my, @Nullable Component help,
		IntConsumer click) {
		LogicUi.button(g, font, x, y, w, 11, label, mx, my, lit, on);
		if (on) {
			zones.add(new Zone(x, y, w, 11, click));
		}
		hint(x, y, w, 11, mx, my, help);
	}

	private void hint(int x, int y, int w, int h, int mx, int my, @Nullable Component help) {
		if (help != null && LogicUi.inside(x, y, w, h, mx, my)) {
			tip = help;
		}
	}

	private void text(GuiGraphicsExtractor g, Component text, int x, int y, int w, int color) {
		g.text(font, LogicUi.trim(font, text.getString(), w), x, y, color, false);
	}

	private void bar(GuiGraphicsExtractor g, int x, int y, int w, double fraction, int color) {
		g.fill(x, y, x + w, y + 3, 0xFF15181B);
		g.fill(x, y, x + (int) Math.round(w * Math.clamp(fraction, 0, 1)), y + 3, color);
	}

	private static String power(double kw) {
		if (kw >= 500 * CreativeGeneratorBlockEntity.OUTPUT_MW) {
			return tr("power.infinite").getString();
		}
		return Math.abs(kw) >= 1000 ? String.format(Locale.FRANCE, "%.2f MW", kw / 1000) : String.format(Locale.FRANCE, "%.0f kW", kw);
	}

	private static String number(double value) {
		return value == Math.rint(value) ? String.format(Locale.FRANCE, "%.0f", value) : String.format(Locale.FRANCE, "%.2f", value);
	}

	// --- Dessin ---------------------------------------------------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
		zones.clear();
		tip = null;
		HudPayload hud = CombatClientState.hud();
		LogicUi.panel(g, left, top, W, H);
		g.text(font, title, left + PAD, top + 5, LogicUi.AMBER, false);
		String[] tabs = {"tab.weapons", "tab.power", "tab.damage"};
		int x = left + W - PAD - 3 * 76 + 4;
		for (int i = 0; i < tabs.length; i++) {
			int page = i;
			button(g, x + i * 76, top + 3, 72, tr(tabs[i]), tab == i, true, mx, my, null, b -> {
				tab = page;
				scroll = 0;
				ticks = 0;
				endRename(true);
			});
		}
		if (tab == 0) {
			weapons(g, hud, mx, my);
		} else if (tab == 1) {
			power(g, hud, mx, my);
		} else {
			damage(g, mx, my);
		}
		super.extractRenderState(g, mx, my, partial);
		if (tip != null) {
			g.setTooltipForNextFrame(font, font.split(tip, 210), mx, my);
		}
	}

	// --- Armes et groupes -----------------------------------------------------------------------------------------------------

	private void weapons(GuiGraphicsExtractor g, HudPayload hud, int mx, int my) {
		HudPayload.Groups groups = hud.groups();
		int y = top + 19;
		for (int group : groups.order()) {
			int x = left + PAD;
			int color = CombatHud.COLORS[group];
			CombatHud.shape(g, x + 4, y + 5, 3, group, color);
			if (renaming == group) {
				rename.setX(x + 12);
				rename.setY(y);
			} else {
				text(g, CombatClientState.groupName(group), x + 12, y + 2, 78, color);
				zones.add(new Zone(x + 12, y, 78, 11, b -> startRename(group)));
				hint(x + 12, y, 78, 11, mx, my, tr("rename"));
			}
			boolean active = (groups.active() & 1 << group) != 0;
			button(g, x + 94, y, 38, tr(active ? "on" : "off"), active, true, mx, my, tr("group.active.tip"), b -> CombatClientState.send(Op.GROUP_TOGGLE, group, 0));
			int mode = Math.floorMod(groups.modes()[group], 3);
			button(g, x + 135, y, 60, tr("mode." + mode), false, true, mx, my, tr("mode." + mode + ".tip"),
				b -> CombatClientState.send(Op.GROUP_MODE, group, Math.floorMod(mode + (b == 1 ? 2 : 1), 3)));
			button(g, x + 198, y, 44, tr("track"), groups.tracked() == group, true, mx, my, tr("track.tip"), b -> CombatClientState.send(Op.TRACK, group, 0));
			int weight = groups.weights()[group];
			button(g, x + 245, y, 12, Component.literal("−"), false, true, mx, my, tr("weight.tip"), b -> CombatClientState.send(Op.GROUP_WEIGHT, group, weight - 5));
			g.centeredText(font, String.valueOf(weight), x + 270, y + 2, LogicUi.TEXT);
			button(g, x + 283, y, 12, Component.literal("+"), false, true, mx, my, tr("weight.tip"), b -> CombatClientState.send(Op.GROUP_WEIGHT, group, weight + 5));
			button(g, x + 299, y, 12, Component.literal("↑"), false, true, mx, my, tr("move.tip"), b -> CombatClientState.send(Op.GROUP_MOVE, group, 0));
			button(g, x + 313, y, 12, Component.literal("↓"), false, true, mx, my, tr("move.tip"), b -> CombatClientState.send(Op.GROUP_MOVE, group, 1));
			long count = hud.arms().stream().filter(arm -> (arm.groups() & 1 << group) != 0).count();
			g.text(font, "×" + count, x + 332, y + 2, LogicUi.TEXT_DIM, false);
			y += ROW;
		}
		y += 3;
		LogicUi.well(g, left + PAD, y, W - 2 * PAD, LIST_ROWS * ROW + 2);
		List<HudPayload.Arm> arms = hud.arms();
		scroll = Math.clamp(scroll, 0, Math.max(0, arms.size() - LIST_ROWS));
		if (arms.isEmpty()) {
			g.centeredText(font, tr("no_weapon"), left + W / 2, y + 38, LogicUi.TEXT_DIM);
		}
		for (int i = 0; i < LIST_ROWS && scroll + i < arms.size(); i++) {
			arm(g, arms.get(scroll + i), y + 1 + i * ROW, mx, my);
		}
		LogicUi.scrollbar(g, left + W - PAD - 4, y + 1, LIST_ROWS * ROW, scroll, LIST_ROWS, arms.size());
		y += LIST_ROWS * ROW + 6;
		int flags = groups.flags();
		button(g, left + PAD, y, 88, tr("axes"), (flags & ShipPrefs.AXES) != 0, true, mx, my, tr("axes.tip"), b -> CombatClientState.send(Op.FLAG, ShipPrefs.AXES, 0));
		button(g, left + PAD + 91, y, 88, tr("markers"), (flags & ShipPrefs.MARKERS) != 0, true, mx, my, tr("markers.tip"),
			b -> CombatClientState.send(Op.FLAG, ShipPrefs.MARKERS, 0));
		button(g, left + PAD + 182, y, 88, tr("auto"), (flags & ShipPrefs.AUTO) != 0, true, mx, my, tr("auto.tip"), b -> CombatClientState.send(Op.FLAG, ShipPrefs.AUTO, 0));
		button(g, left + PAD + 273, y, 95, tr("axis_distance", CombatClientState.axisDistance()), false, hud.target() == null, mx, my, tr("axis_distance.tip"),
			b -> CombatClientState.nextAxisDistance());
		y += 14;
		Component model = hud.computer() < 0 ? tr("computer.none")
			: tr("computer." + CombatConfig.catalog().targeting().computers().get(hud.computer()).id());
		button(g, left + PAD, y, 179, tr("computer", model), false, true, mx, my, tr("computer.tip"), b -> CombatClientState.send(Op.COMPUTER, 1, 0));
		if (hud.target() != null) {
			button(g, left + PAD + 182, y, 88, tr("release"), false, true, mx, my, null, b -> CombatClientState.send(Op.RELEASE, 0, 0));
		}
		HudPayload.Defense defense = hud.defense();
		String[] modes = {"off", "economy", "full"};
		button(g, left + PAD + 273, y, 95, tr("anti_emp.short", tr("anti_emp." + modes[Math.floorMod(defense.mode(), 3)])), false, defense.turrets() > 0, mx, my,
			tr("anti_emp.tip", defense.ready(), defense.turrets(), defense.rounds()), b -> CombatClientState.send(Op.ANTI_EMP, (defense.mode() + 1) % 3, 0));
		y += 14;
		text(g, tr("hint"), left + PAD, y, W - 2 * PAD, LogicUi.TEXT_DIM);
	}

	private void arm(GuiGraphicsExtractor g, HudPayload.Arm arm, int y, int mx, int my) {
		int x = left + PAD + 2;
		WeaponDef def = CombatClientState.def(arm.weapon());
		ArmState state = ArmState.of(arm.state());
		text(g, CombatClientState.shortName(arm.weapon()), x + 1, y + 2, 82, arm.reference() ? LogicUi.AMBER : LogicUi.TEXT);
		hint(x, y, 82, ROW, mx, my, sheet(def, arm));
		for (int i = 0; i < WeaponCore.GROUPS; i++) {
			int group = i;
			boolean in = (arm.groups() & 1 << i) != 0;
			button(g, x + 86 + i * 14, y, 12, Component.literal(String.valueOf(i + 1)), in, true, mx, my, tr("arm_group.tip", i + 1),
				b -> CombatClientState.send(Op.ARM_GROUP, group, arm.id(), ""));
		}
		int tracked = CombatClientState.hud().groups().tracked();
		button(g, x + 172, y, 14, Component.literal("◎"), arm.reference(), (arm.groups() & 1 << tracked) != 0, mx, my, tr("reference.tip"),
			b -> CombatClientState.send(Op.REFERENCE, tracked, arm.id(), ""));
		bar(g, x + 190, y + 4, 34, arm.charge() / 100.0, LogicUi.CYAN);
		text(g, Component.literal(arm.rounds() < 0 ? "—" : String.valueOf(arm.rounds())), x + 228, y + 2, 26, arm.rounds() == 0 ? LogicUi.BAD : LogicUi.TEXT_DIM);
		Component label = Component.translatable(state.key());
		if (state == ArmState.SERIES && arm.waitTicks() > 0) {
			label = Component.literal(String.format(Locale.FRANCE, "%.2f s", arm.waitTicks() / 20.0));
		} else if (state == ArmState.HOLDING) {
			label = Component.literal(arm.hold() + " %");
		}
		text(g, label, x + 256, y + 2, 66, state.bad() ? LogicUi.BAD : state == ArmState.READY ? LogicUi.GOOD : LogicUi.TEXT_DIM);
		text(g, Component.literal(arm.efficiency() + " %"), x + 326, y + 2, 32, arm.efficiency() < 60 ? LogicUi.BAD : LogicUi.TEXT_DIM);
	}

	/** Fiche d'une arme : chiffres du catalogue en service et état de l'exemplaire. */
	private static Component sheet(WeaponDef def, HudPayload.Arm arm) {
		Component text = Component.translatable("block.spacecraft_combat." + def.id());
		for (Component line : WeaponSheet.lines(def)) {
			text = text.copy().append("\n").append(line);
		}
		if (arm.seriesLeft() >= 0) {
			text = text.copy().append("\n").append(tr("sheet.left", arm.seriesLeft()));
		}
		return text.copy().append("\n").append(tr("sheet.reload_now", arm.charge()));
	}

	private void startRename(int group) {
		endRename(true);
		renaming = group;
		rename.setValue(CombatClientState.hud().groups().names().get(group));
		rename.setVisible(true);
		setFocused(rename);
	}

	private void endRename(boolean keep) {
		if (renaming >= 0 && keep && !rename.getValue().equals(CombatClientState.hud().groups().names().get(renaming))) {
			CombatClientState.send(Op.GROUP_NAME, renaming, 0, rename.getValue());
		}
		renaming = -1;
		if (rename != null) {
			rename.setVisible(false);
			rename.setFocused(false);
		}
	}

	// --- Énergie --------------------------------------------------------------------------------------------------------------

	private void power(GuiGraphicsExtractor g, HudPayload hud, int mx, int my) {
		HudPayload.Power p = hud.power();
		int x = left + PAD;
		int y = top + 20;
		double margin = p.generation() - p.demand();
		text(g, tr("power.generation", power(p.generation())), x, y, 120, LogicUi.TEXT);
		text(g, tr("power.demand", power(p.demand())), x + 122, y, 120, LogicUi.TEXT);
		text(g, tr("power.supplied", power(p.supplied())), x + 244, y, 124, LogicUi.TEXT);
		y += 11;
		text(g, tr("power.battery", number(Math.rint(p.stored() * 10) / 10), number(Math.rint(p.capacity() * 10) / 10)), x, y, 180, LogicUi.TEXT_DIM);
		text(g, tr(margin < 0 ? "power.deficit" : "power.margin", power(Math.abs(margin))), x + 184, y, 90, margin < 0 ? LogicUi.BAD : LogicUi.GOOD);
		// Autonomie : seulement si les batteries couvrent vraiment un déficit.
		if (margin < -1 && p.stored() > 0 && p.supplied() >= p.demand() * 0.99) {
			double seconds = p.stored() / -margin * 3600;
			text(g, tr("power.autonomy", String.format(Locale.FRANCE, "%d:%02d", (long) seconds / 60, (long) seconds % 60)), x + 276, y, 92, LogicUi.AMBER);
		}
		y += 15;
		g.fill(x, y, left + W - PAD, y + 1, LogicUi.EDGE_LIGHT);
		y += 4;
		if (p.profile() < 0) {
			text(g, tr("no_distributor"), x, y, W - 2 * PAD, LogicUi.AMBER);
			y += 14;
		} else {
			List<String> profiles = CombatOptions.PROFILES;
			int w = (W - 2 * PAD) / 6;
			for (int i = 0; i <= profiles.size(); i++) {
				int profile = i;
				button(g, x + i * w, y, w - 2, CombatHud.profile(i), p.profile() == i, true, mx, my, tr("profile.tip." + (i < profiles.size() ? profiles.get(i) : "custom")),
					b -> CombatClientState.send(Op.PROFILE, profile, 0));
			}
			y += 15;
			double sum = 0;
			for (float weight : p.weights()) {
				sum += weight;
			}
			for (int i = 0; i < CombatOptions.CATEGORIES.size(); i++) {
				int category = i;
				int weight = Math.round(p.weights()[i]);
				text(g, tr("category." + CombatOptions.CATEGORIES.get(i)), x, y + 2, 86, LogicUi.TEXT);
				bar(g, x + 90, y + 4, 180, sum <= 0 ? 0 : p.weights()[i] / sum, LogicUi.CYAN);
				g.text(font, (sum <= 0 ? 0 : Math.round(100 * p.weights()[i] / sum)) + " %", x + 276, y + 2, LogicUi.TEXT, false);
				// Depuis un profil fixe, le serveur part de ses valeurs et passe en Perso.
				button(g, x + 310, y, 14, Component.literal("−"), false, weight > 0, mx, my, tr("category.tip"),
					b -> CombatClientState.send(Op.WEIGHT, category, Math.max(0, weight - (b == 1 ? 1 : 5))));
				button(g, x + 328, y, 14, Component.literal("+"), false, weight < 100, mx, my, tr("category.tip"),
					b -> CombatClientState.send(Op.WEIGHT, category, Math.min(100, weight + (b == 1 ? 1 : 5))));
				y += ROW;
			}
			y += 3;
			text(g, tr("reserve"), x, y + 2, 86, LogicUi.TEXT);
			int at = x + 90;
			for (int preset : CombatConfig.catalog().reserve().presets()) {
				button(g, at, y, 36, Component.literal(preset + " %"), p.reserve() == preset, true, mx, my, tr("reserve.tip"), b -> CombatClientState.send(Op.RESERVE, preset, 0));
				at += 39;
			}
			if (p.suspended()) {
				text(g, tr(p.forced() ? "reserve.forced" : "reserve.suspended"), at + 4, y + 2, left + W - PAD - at - 4, LogicUi.BAD);
			}
			y += 16;
		}
		g.fill(x, y, left + W - PAD, y + 1, LogicUi.EDGE_LIGHT);
		y += 4;
		if (p.relay() == 0) {
			text(g, tr("no_relay"), x, y, W - 2 * PAD, LogicUi.AMBER);
			return;
		}
		boolean on = p.relay() == 2;
		button(g, x, y, 130, tr(on ? "relay.on" : "relay.off"), on, true, mx, my, tr("relay.tip"), b -> CombatClientState.send(Op.RELAY, on ? 0 : 1, 0));
		button(g, x + 134, y, W - 2 * PAD - 134, tr("shed_order." + Math.floorMod(p.order(), 6)), false, true, mx, my, tr("relay.order.tip"),
			b -> CombatClientState.send(Op.RELAY_ORDER, Math.floorMod(p.order() + (b == 1 ? 5 : 1), 6), 0));
		y += 14;
		String[] names = {"shed.industry", "shed.secondary", "shed.primary"};
		for (int i = 0; i < 3; i++) {
			boolean cut = p.shedCap()[i] < p.shedDemand()[i] - 0.5F;
			text(g, tr(names[i]), x, y, 86, LogicUi.TEXT);
			text(g, Float.isInfinite(p.shedCap()[i]) ? tr("shed.free", power(p.shedDemand()[i]), power(p.shedSupplied()[i]))
				: tr("shed.line", power(p.shedDemand()[i]), power(p.shedCap()[i]), power(p.shedSupplied()[i])), x + 90, y, 210, cut ? LogicUi.AMBER : LogicUi.TEXT_DIM);
			if (cut) {
				text(g, tr("shed.cut"), x + 304, y, 64, LogicUi.BAD);
			}
			y += 10;
		}
		if (on && p.shedWait() > 0) {
			text(g, tr("shed.wait", String.format(Locale.FRANCE, "%.1f", p.shedWait() / 20.0)), x, y, W - 2 * PAD, LogicUi.TEXT_DIM);
		} else if (on && p.supplied() < p.demand() * 0.99) {
			text(g, tr("shed.residual"), x, y, W - 2 * PAD, LogicUi.BAD);
		}
	}

	// --- Avaries --------------------------------------------------------------------------------------------------------------

	private void damage(GuiGraphicsExtractor g, int mx, int my) {
		DamagePayload damage = CombatClientState.damage();
		int x = left + PAD;
		int y = top + 20;
		text(g, tr("damage.functions"), x, y, 150, LogicUi.TEXT_DIM);
		int row = y + 12;
		for (DamagePayload.Function function : damage.functions()) {
			if (row > top + H - 12) {
				break;
			}
			int color = function.efficiency() >= 80 ? LogicUi.GOOD : function.efficiency() >= 40 ? LogicUi.AMBER : LogicUi.BAD;
			text(g, tr("function." + function.key()), x, row, 88, LogicUi.TEXT);
			g.text(font, "×" + function.count(), x + 90, row, LogicUi.TEXT_DIM, false);
			g.text(font, function.efficiency() + " %", x + 114, row, color, false);
			bar(g, x, row + 9, 138, function.efficiency() / 100.0, color);
			row += 14;
		}
		int ux = x + 148;
		int uw = W - 2 * PAD - 148;
		text(g, tr("damage.units", damage.units().size()), ux, y, uw, LogicUi.TEXT_DIM);
		LogicUi.well(g, ux, y + 10, uw, UNIT_ROWS * ROW + 2);
		scroll = Math.clamp(scroll, 0, Math.max(0, damage.units().size() - UNIT_ROWS));
		if (damage.units().isEmpty()) {
			g.centeredText(font, tr("damage.none"), ux + uw / 2, y + 80, LogicUi.GOOD);
		}
		for (int i = 0; i < UNIT_ROWS && scroll + i < damage.units().size(); i++) {
			DamagePayload.Unit unit = damage.units().get(scroll + i);
			int uy = y + 12 + i * ROW;
			boolean marked = unit.pos().equals(CombatClientState.located());
			text(g, unit.name(), ux + 3, uy + 1, 96, marked ? LogicUi.AMBER : LogicUi.TEXT);
			String emp = unit.empTicks() > 0 ? "EMP " + seconds(unit.empTicks()) : unit.immunityTicks() > 0 ? "◇ " + seconds(unit.immunityTicks())
				: unit.empPoints() > 0 ? unit.empPoints() + " EMP" : "";
			g.text(font, emp.isEmpty() ? tr("damage.integrity", unit.integrity(), unit.efficiency())
				: tr("damage.integrity_only", unit.integrity()), ux + 102, uy + 1, unit.efficiency() == 0 ? LogicUi.BAD : LogicUi.TEXT_DIM, false);
			text(g, Component.literal(emp), ux + 162, uy + 1, uw - 170, unit.empTicks() > 0 ? 0xFFC58CFF : LogicUi.TEXT_DIM);
			zones.add(new Zone(ux, uy, uw - 6, ROW, b -> CombatClientState.locate(unit.pos())));
			hint(ux, uy, uw - 6, ROW, mx, my, tr("damage.tip", unit.pos().getX(), unit.pos().getY(), unit.pos().getZ()));
		}
		LogicUi.scrollbar(g, ux + uw - 5, y + 11, UNIT_ROWS * ROW, scroll, UNIT_ROWS, damage.units().size());
	}

	private static String seconds(int ticks) {
		return String.format(Locale.FRANCE, "%.1f s", ticks / 20.0);
	}

	// --- Entrées --------------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (super.mouseClicked(event, twice)) {
			return true;
		}
		endRename(true);
		for (Zone zone : List.copyOf(zones)) {
			if (LogicUi.inside(zone.x(), zone.y(), zone.w(), zone.h(), event.x(), event.y())) {
				zone.click().accept(event.button());
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		scroll -= (int) Math.signum(sy);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (renaming >= 0) {
			if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER || event.key() == GLFW.GLFW_KEY_ESCAPE) {
				endRename(event.key() != GLFW.GLFW_KEY_ESCAPE);
				return true;
			}
			return super.keyPressed(event) || true;
		}
		if (CombatKeys.TERMINAL.matches(event) || minecraft.options.keyInventory.matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

}
