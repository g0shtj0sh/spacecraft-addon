package fr.spacetractor.client;

import com.spacecraft.client.logic.ClientBlockScreens;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.CommonConfig;
import com.spacecraft.logic.config.ConfigValue;
import fr.spacetractor.TractorConfig;
import fr.spacetractor.TractorBlockEntity;
import fr.spacetractor.TractorMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;

/** L'écran du rayon tracteur : attirer (violet) ou repousser (bleu), allumer ou éteindre, et les petits réglages dessous. */
public final class TractorScreen extends AbstractContainerScreen<TractorMenu> implements ClientBlockScreens.StateListener {
	private static final int W = 212, H = 183, LEFT = 8, RIGHT = 108, COLUMN = 96, TILE_Y = 37, TILE_H = 58, POWER_Y = 101, SET_Y = 126, ALLOW_Y = 162;
	/** Les trois cases du bas : leur place et leur largeur. */
	private static final int[] ALLOW_X = {8, 66, 141}, ALLOW_W = {54, 71, 63};
	private static final String GUI = "gui.spacetractor.";
	/** Du plus clair au plus sombre, les tons des ondes. */
	private static final int[] PULL = {0xF2DCFF, 0xC46CFF, 0x933CF5}, PUSH = {0xDCF4FF, 0x6CC8FF, 0x3C86F5};

	private boolean received, on, built = true, push, ships, items, players, bad;
	private int range, stop, kw, mass;
	private String status = "";

	public TractorScreen(TractorMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, W, H);
	}

	@Override
	protected void init() {
		super.init();
		CompoundTag state = ClientBlockScreens.state(menu.containerId);
		if (state != null) {
			onState(state);
		}
	}

	@Override
	public void removed() {
		super.removed();
		ClientBlockScreens.forget(menu.containerId);
	}

	@Override
	public int stateContainerId() {
		return menu.containerId;
	}

	@Override
	public void onState(CompoundTag state) {
		received = true;
		on = state.getBooleanOr(BlockConfigService.ENABLED, false);
		built = state.getBooleanOr(BlockConfigService.FUNCTIONAL, true);
		for (BlockConfigService.FieldValue field : BlockConfigService.values(state)) {
			switch (field.value()) {
				case ConfigValue.Num number when field.id() == TractorBlockEntity.FIELD_PUSH -> push = number.value() == 1;
				case ConfigValue.Num number when field.id() == TractorBlockEntity.FIELD_RANGE -> range = (int) number.value();
				case ConfigValue.Num number when field.id() == TractorBlockEntity.FIELD_STOP -> stop = (int) number.value();
				case ConfigValue.Bool yes when field.id() == TractorBlockEntity.FIELD_SHIPS -> ships = yes.value();
				case ConfigValue.Bool yes when field.id() == TractorBlockEntity.FIELD_ITEMS -> items = yes.value();
				case ConfigValue.Bool yes when field.id() == TractorBlockEntity.FIELD_PLAYERS -> players = yes.value();
				default -> {
				}
			}
		}
		CompoundTag custom = state.getCompoundOrEmpty(BlockConfigService.CUSTOM);
		status = custom.getStringOr(BlockConfigService.STATUS, "");
		bad = custom.getBooleanOr(BlockConfigService.STATUS_BAD, false);
		kw = custom.getIntOr(TractorBlockEntity.KW, 0);
		mass = custom.getIntOr(TractorBlockEntity.MASS, 0);
	}

	// ---------------------------------------------------------------- dessin

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		int x = leftPos, y = topPos;
		LogicUi.panel(g, x, y, W, H);
		LogicUi.header(g, x, y, W);
		String power = kw + " kW";
		g.text(font, LogicUi.trim(font, title.getString(), 140), x + 8, y + 5, LogicUi.AMBER, false);
		g.text(font, power, x + W - 8 - font.width(power), y + 5, LogicUi.TEXT_DIM, false);
		if (!received) {
			return;
		}
		int tone = 0xFF000000 | (push ? PUSH : PULL)[1];
		// L'état, avec son voyant.
		LogicUi.well(g, x + LEFT, y + 19, W - 16, 13);
		int light = !built || bad ? LogicUi.BAD : on ? tone : 0xFF4A525B;
		g.fill(x + LEFT + 4, y + 23, x + LEFT + 9, y + 28, light);
		String said = Component.translatable(!built ? GUI + "unbuilt" : on && !status.isEmpty() ? status : GUI + "off").getString();
		String weight = on && mass > 0 ? Component.translatable(GUI + "mass", mass).getString() : "";
		g.text(font, LogicUi.trim(font, said, W - 36 - font.width(weight)), x + LEFT + 13, y + 22, !built || bad ? LogicUi.BAD : on ? LogicUi.TEXT : LogicUi.TEXT_DIM, false);
		g.text(font, weight, x + W - 12 - font.width(weight), y + 22, LogicUi.AMBER, false);

		tile(g, x + LEFT, y + TILE_Y, false, mouseX, mouseY);
		tile(g, x + RIGHT, y + TILE_Y, true, mouseX, mouseY);

		// L'interrupteur.
		boolean over = LogicUi.inside(x + LEFT, y + POWER_Y, W - 16, 18, mouseX, mouseY);
		PowerSwitch.draw(g, font, x + LEFT, y + POWER_Y, W - 16, on, over, Component.translatable(GUI + (on ? "switch.on" : "switch.off")));

		stepper(g, x + LEFT, y + SET_Y, "range.short", range, mouseX, mouseY);
		stepper(g, x + RIGHT, y + SET_Y, "stop.short", stop, mouseX, mouseY);
		allow(g, 0, "items", items, mouseX, mouseY);
		allow(g, 1, "ships.short", ships, mouseX, mouseY);
		allow(g, 2, "players", players, mouseX, mouseY);
	}

	/** Une grande case : le bloc, une caisse, et les ondes entre les deux, qui bougent quand ce sens est choisi et allumé. */
	private void tile(GuiGraphicsExtractor g, int x, int y, boolean away, int mouseX, int mouseY) {
		boolean chosen = push == away, live = chosen && on, over = LogicUi.inside(x, y, COLUMN, TILE_H, mouseX, mouseY);
		int[] tones = away ? PUSH : PULL;
		int edge = chosen ? 0xFF000000 | tones[1] : over ? LogicUi.AMBER : LogicUi.EDGE_LIGHT;
		int thick = chosen ? 2 : 1;
		g.fill(x - 1, y - 1, x + COLUMN + 1, y + TILE_H + 1, edge);
		g.fill(x - 1 + thick, y - 1 + thick, x + COLUMN + 1 - thick, y + TILE_H + 1 - thick, 0xFF15181B);
		if (chosen) {
			g.fillGradient(x + 1, y + 1, x + COLUMN - 1, y + TILE_H - 1, 0x10000000 | tones[2], 0x48000000 | tones[2]);
		}
		int cy = y + 21;
		double time = live ? Util.getMillis() / 1500.0 : 0.2;
		int glow = chosen ? on ? 255 : 170 : 80;
		for (int wave = 0; wave < 3; wave++) {
			double part = (time + wave / 3.0) % 1;
			double far = away ? part : 1 - part;
			double fade = Math.min(1, Math.min(far, 1 - far) * 5);
			arc(g, x + 14, cy, 8 + far * 48, tones, (int) (glow * fade));
		}
		// Le bloc, sa plaque et sa lentille.
		int plate = chosen ? 0xFFC9CED4 : 0xFF7C848D;
		g.fill(x + 6, cy - 9, x + 16, cy + 9, LogicUi.EDGE_DARK);
		g.fill(x + 7, cy - 8, x + 15, cy + 8, plate);
		g.fill(x + 7, cy - 8, x + 9, cy - 6, 0xFFE08A2C);
		g.fill(x + 7, cy + 6, x + 9, cy + 8, 0xFFE08A2C);
		g.fill(x + 12, cy - 5, x + 17, cy + 5, LogicUi.EDGE_DARK);
		g.fill(x + 13, cy - 4, x + 17, cy + 4, (chosen ? 0xFF000000 : 0x80000000) | tones[1]);
		// La caisse glisse dans le sens du rayon.
		int slide = live ? (int) (time % 1 * 10) : 0;
		int bx = x + 72 + (away ? slide - 4 : 4 - slide);
		g.fill(bx, cy - 6, bx + 12, cy + 6, LogicUi.EDGE_DARK);
		g.fill(bx + 1, cy - 5, bx + 11, cy + 5, chosen ? 0xFF9AA3AC : 0xFF5D656E);
		g.fill(bx + 1, cy - 1, bx + 11, cy + 1, chosen ? 0xFFE08A2C : 0xFF6B5236);
		// Le nom et sa flèche.
		String name = Component.translatable(GUI + (away ? "push" : "pull")).getString();
		int color = chosen ? 0xFF000000 | tones[0] : over ? LogicUi.TEXT : LogicUi.TEXT_DIM;
		int tx = x + (COLUMN - font.width(name) - 9) / 2, ty = y + TILE_H - 14;
		g.text(font, name, away ? tx : tx + 9, ty, color, false);
		int ax = away ? tx + font.width(name) + 4 : tx;
		for (int i = 0; i < 4; i++) {
			int column = away ? ax + i : ax + 3 - i;
			g.fill(column, ty + i, column + 1, ty + 7 - i, color);
		}
	}

	/** Un arc en gros pixels de 2, ouvert vers le bloc. */
	private static void arc(GuiGraphicsExtractor g, int cx, int cy, double radius, int[] tones, int alpha) {
		if (alpha < 8) {
			return;
		}
		int half = (int) (3 + radius * 0.28);
		for (int dy = -half; dy < half; dy += 2) {
			int at = (int) (Math.sqrt(Math.max(0, radius * radius - (dy + 1) * (dy + 1) * 2.2)) / 2) * 2;
			for (int i = 0; i < 3; i++) {
				int px = cx + at - i * 2;
				if (px > cx + 2) {
					g.fill(px, cy + dy, px + 2, cy + dy + 2, alpha * (3 - i) / 3 << 24 | tones[i]);
				}
			}
		}
	}

	private void stepper(GuiGraphicsExtractor g, int x, int y, String key, int value, int mouseX, int mouseY) {
		g.text(font, LogicUi.trim(font, Component.translatable(GUI + key).getString(), COLUMN), x, y, LogicUi.TEXT_DIM, false);
		LogicUi.button(g, font, x + 1, y + 13, 15, 13, Component.literal("-"), mouseX, mouseY, false, true);
		LogicUi.button(g, font, x + COLUMN - 16, y + 13, 15, 13, Component.literal("+"), mouseX, mouseY, false, true);
		LogicUi.well(g, x + 19, y + 13, COLUMN - 38, 13);
		String text = Component.translatable(GUI + "blocks", value).getString();
		g.text(font, text, x + (COLUMN - font.width(text)) / 2, y + 16, LogicUi.AMBER, false);
	}

	private void allow(GuiGraphicsExtractor g, int index, String key, boolean yes, int mouseX, int mouseY) {
		int x = leftPos + ALLOW_X[index], y = topPos + ALLOW_Y;
		boolean over = overAllow(index, mouseX, mouseY);
		g.fill(x, y + 1, x + 11, y + 12, over ? LogicUi.AMBER : LogicUi.EDGE_LIGHT);
		g.fill(x + 1, y + 2, x + 10, y + 11, LogicUi.EDGE_DARK);
		if (yes) {
			g.fill(x + 3, y + 4, x + 8, y + 9, LogicUi.GOOD);
		}
		g.text(font, LogicUi.trim(font, Component.translatable(GUI + key).getString(), ALLOW_W[index] - 14), x + 14, y + 3, yes ? LogicUi.TEXT : LogicUi.TEXT_DIM, false);
	}

	private boolean overAllow(int index, double x, double y) {
		return LogicUi.inside(leftPos + ALLOW_X[index], topPos + ALLOW_Y, ALLOW_W[index], 13, x, y);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	// ---------------------------------------------------------------- souris

	private boolean send(int field, ConfigValue value) {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
		ClientBlockScreens.send(menu.containerId, field, value);
		return true;
	}

	/** +1 ou -1 selon le bouton touché, 0 sinon. */
	private int step(int x, double mx, double my) {
		int y = topPos + SET_Y + 13;
		return LogicUi.inside(x, y - 1, 17, 15, mx, my) ? -1 : LogicUi.inside(x + COLUMN - 17, y - 1, 17, 15, mx, my) ? 1 : 0;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		if (!received || event.button() != 0) {
			return super.mouseClicked(event, doubleClick);
		}
		int left = leftPos + LEFT, right = leftPos + RIGHT, times = event.hasShiftDown() ? 5 : 1;
		for (boolean away : new boolean[] {false, true}) {
			if (LogicUi.inside(away ? right : left, topPos + TILE_Y, COLUMN, TILE_H, mx, my)) {
				push = away;
				return send(TractorBlockEntity.FIELD_PUSH, new ConfigValue.Num(away ? 1 : 0));
			}
		}
		if (LogicUi.inside(left, topPos + POWER_Y, W - 16, 18, mx, my)) {
			on = !on;
			return send(CommonConfig.ENABLED, new ConfigValue.Bool(on));
		}
		if (step(left, mx, my) != 0) {
			// Le serveur ramène la portée à son propre maximum.
			range = Math.clamp(range + step(left, mx, my) * times, 4, TractorConfig.tractorMaxRange);
			return send(TractorBlockEntity.FIELD_RANGE, new ConfigValue.Num(range));
		}
		if (step(right, mx, my) != 0) {
			stop = Math.clamp(stop + step(right, mx, my) * times, 1, 16);
			return send(TractorBlockEntity.FIELD_STOP, new ConfigValue.Num(stop));
		}
		if (overAllow(0, mx, my)) {
			items = !items;
			return send(TractorBlockEntity.FIELD_ITEMS, new ConfigValue.Bool(items));
		}
		if (overAllow(2, mx, my)) {
			players = !players;
			return send(TractorBlockEntity.FIELD_PLAYERS, new ConfigValue.Bool(players));
		}
		if (overAllow(1, mx, my)) {
			ships = !ships;
			return send(TractorBlockEntity.FIELD_SHIPS, new ConfigValue.Bool(ships));
		}
		return super.mouseClicked(event, doubleClick);
	}
}
