package fr.spaceaddition.client;

import com.spacecraft.client.logic.ClientBlockScreens;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.CommonConfig;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.cloak.CloakBlockEntity;
import fr.spaceaddition.cloak.CloakBlockEntity.Phase;
import fr.spaceaddition.cloak.CloakMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** L'écran du camouflage : le vaisseau en hologramme part en pixels, les secondes en grand, et les vingt-sept morceaux du cube en jauge. */
public final class CloakScreen extends AbstractContainerScreen<CloakMenu> implements ClientBlockScreens.StateListener {
	private static final int W = 280, H = 182, TOP = 20, SHIP_X = 122, SIDE = 106, LEFT = 8, BAR_Y = 138, BAR_H = 13, POWER_Y = 157, CUBES = 27;
	private static final int GREEN = 0x5CE6B4;
	private static final String GUI = "gui.spaceshield.cloak.";

	private boolean received, on, built = true, bad;
	private int kw, use, blocks, left, most = 1, full;
	private double charge, shown = -1, gone;
	private Phase phase = Phase.OFF;
	private String status = "";
	private @Nullable ShipHologram hologram;
	private int shipId = -1;
	private double turn = 0.7, tilt = 0.38;
	private boolean dragging;
	private long last;

	public CloakScreen(CloakMenu menu, Inventory inventory, Component title) {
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
		if (hologram != null) {
			hologram.close();
			hologram = null;
		}
	}

	@Override
	public int stateContainerId() {
		return menu.containerId;
	}

	@Override
	public void onState(CompoundTag state) {
		on = state.getBooleanOr(BlockConfigService.ENABLED, false);
		built = state.getBooleanOr(BlockConfigService.FUNCTIONAL, true);
		CompoundTag custom = state.getCompoundOrEmpty(BlockConfigService.CUSTOM);
		status = custom.getStringOr(BlockConfigService.STATUS, "");
		bad = custom.getBooleanOr(BlockConfigService.STATUS_BAD, false);
		kw = custom.getIntOr(CloakBlockEntity.KW, 0);
		use = custom.getIntOr(CloakBlockEntity.USE, 0);
		charge = custom.getIntOr(CloakBlockEntity.CHARGE, 0) / 1000.0;
		blocks = custom.getIntOr(CloakBlockEntity.BLOCKS, 0);
		left = custom.getIntOr(CloakBlockEntity.LEFT, 0);
		most = Math.max(1, custom.getIntOr(CloakBlockEntity.MOST, 1));
		full = custom.getIntOr(CloakBlockEntity.FULL, 0);
		phase = Phase.values()[Mth.clamp(custom.getIntOr(CloakBlockEntity.PHASE, 0), 0, Phase.values().length - 1)];
		if (!received) {
			gone = phase.on() ? 1 : 0;
		}
		received = true;
		int id = custom.getIntOr(CloakBlockEntity.SHIP, -1);
		if (id != shipId || hologram == null) {
			if (hologram != null) {
				hologram.close();
				hologram = null;
			}
			shipId = id;
			if (minecraft.level != null && minecraft.level.getEntity(id) instanceof ShipEntity ship) {
				hologram = new ShipHologram(ship);
			}
		}
	}

	// ---------------------------------------------------------------- dessin

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		int x = leftPos, y = topPos;
		LogicUi.panel(g, x, y, W, H);
		LogicUi.header(g, x, y, W);
		g.text(font, LogicUi.trim(font, title.getString(), 190), x + 8, y + 5, LogicUi.AMBER, false);
		if (blocks > 0) {
			String size = Component.translatable("gui.spaceshield.blocks", String.format(Locale.ROOT, "%,d", blocks).replace(',', ' ')).getString();
			g.text(font, size, x + W - 8 - font.width(size), y + 5, LogicUi.TEXT_DIM, false);
		}
		if (!received) {
			return;
		}
		long now = Util.getMillis();
		double dt = last == 0 ? 0 : Math.min(0.1, (now - last) / 1000.0), time = now / 1000.0;
		last = now;
		shown = shown < 0 ? charge : shown + (charge - shown) * (1 - Math.exp(-dt * 7));
		double goal = phase == Phase.CLOAKED ? 1 : phase == Phase.SEEN ? 0.45 + 0.35 * Math.sin(time * 9) : 0;
		gone = gone < goal ? Math.min(goal, gone + dt * 1.1) : Math.max(goal, gone - dt * 1.4);
		if (!dragging) {
			turn += dt * 0.35;
		}
		boolean live = built && phase != Phase.OFF;
		int accent = !live ? LogicUi.TEXT_DIM : phase == Phase.SEEN || phase == Phase.STARVED ? LogicUi.BAD : 0xFF000000 | GREEN;
		clock(g, x + LEFT, y + TOP, accent, live, now);
		card(g, x + LEFT, y + 78, "full", phase.on() ? Component.translatable(GUI + "running").getString() : full > 0 ? Component.translatable(GUI + "in", full).getString()
			: Component.translatable(GUI + (charge >= 1 ? "whole" : "stuck")).getString(), charge >= 1 ? LogicUi.GOOD : phase == Phase.STARVED ? LogicUi.BAD : LogicUi.AMBER, accent);
		card(g, x + LEFT, y + 108, "power", kw + " kW", phase == Phase.STARVED ? LogicUi.BAD : LogicUi.AMBER, accent);
		picture(g, x + SHIP_X, y + TOP, accent, live, time);
		bar(g, x + LEFT, y + BAR_Y, accent, time);
		if (LogicUi.inside(x + LEFT, y + BAR_Y, W - 16, BAR_H, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable(GUI + "start"), mouseX, mouseY);
		} else if (LogicUi.inside(x + LEFT, y + 108, SIDE, 26, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable(GUI + "use", use), mouseX, mouseY);
		}
		PowerSwitch.draw(g, font, x + LEFT, y + POWER_Y, W - 16, on, LogicUi.inside(x + LEFT, y + POWER_Y, W - 16, PowerSwitch.HEIGHT, mouseX, mouseY),
			Component.translatable(GUI + (on ? "switch.on" : "switch.off")));
	}

	/** Les secondes d'invisibilité, en grand, avec un tour de cadran qui se vide. */
	private void clock(GuiGraphicsExtractor g, int x, int y, int accent, boolean live, long now) {
		LogicUi.well(g, x, y, SIDE, 54);
		g.text(font, LogicUi.trim(font, Component.translatable(GUI + (phase.on() ? "left" : "ready")).getString(), SIDE - 10), x + 6, y + 5, LogicUi.TEXT_DIM, false);
		boolean ending = phase.on() && left <= 5 && now / 250 % 2 == 0;
		int color = !live ? LogicUi.TEXT_DIM : ending ? LogicUi.BAD : accent;
		String big = String.valueOf(left);
		g.pose().pushMatrix();
		g.pose().translate(x + 7, y + 20);
		g.pose().scale(3, 3);
		g.text(font, big, 0, 0, color, false);
		g.pose().popMatrix();
		g.text(font, "s", x + 9 + font.width(big) * 3, y + 34, color, false);
		// Le cadran : vingt-quatre points en rond.
		int cx = x + SIDE - 24, cy = y + 32;
		double part = Mth.clamp(phase.on() ? (double) left / most : shown, 0, 1);
		for (int i = 0; i < 24; i++) {
			double way = i * Math.PI / 12;
			int px = cx + (int) Math.round(Math.sin(way) * 15), py = cy - (int) Math.round(Math.cos(way) * 15);
			g.fill(px - 1, py - 1, px + 1, py + 1, i < part * 24 - 0.02 && live ? color : 0xFF2C343B);
		}
		int eye = phase.on() ? 3 : 5;
		g.fill(cx - eye, cy - eye, cx + eye, cy + eye, live ? 0x30000000 | color & 0xFFFFFF : 0xFF22282E);
		g.fill(cx - 2, cy - 2, cx + 2, cy + 2, live ? color : 0xFF3A444C);
	}

	private void card(GuiGraphicsExtractor g, int x, int y, String key, String value, int color, int accent) {
		LogicUi.well(g, x, y, SIDE, 26);
		g.fill(x + SIDE - 2, y, x + SIDE, y + 26, built && phase != Phase.OFF ? accent : LogicUi.EDGE_LIGHT);
		g.text(font, LogicUi.trim(font, Component.translatable(GUI + key).getString(), SIDE - 12), x + 6, y + 4, LogicUi.TEXT_DIM, false);
		g.text(font, LogicUi.trim(font, value, SIDE - 12), x + 6, y + 15, color, false);
	}

	private void picture(GuiGraphicsExtractor g, int x, int y, int accent, boolean live, double time) {
		int w = ShipHologram.W, h = ShipHologram.H;
		boolean wrong = !built || bad;
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, phase.on() ? accent : LogicUi.EDGE_LIGHT);
		if (hologram != null) {
			hologram.draw(g, x, y, new ShipHologram.View(turn, tilt, live, GREEN, time, gone));
		} else {
			g.fill(x, y, x + w, y + h, 0xFF0D1115);
		}
		String key = !built ? "gui.spaceshield.unbuilt" : status.isEmpty() ? GUI + "status.ready" : status;
		List<FormattedCharSequence> lines = font.split(Component.translatable(key), w - 24);
		int rows = Math.min(2, lines.size()), top = y + h - 6 - rows * 10;
		g.fillGradient(x, top - 12, x + w, top - 2, 0x000D1115, 0xC80D1115);
		g.fill(x, top - 2, x + w, y + h, 0xC80D1115);
		g.fill(x + 8, top + 2, x + 13, top + 7, wrong ? (int) (time * 3) % 2 == 0 ? LogicUi.BAD : 0xFF6B2C22 : live ? 0xFF000000 | GREEN : 0xFF4A525B);
		for (int i = 0; i < rows; i++) {
			g.text(font, lines.get(i), x + 17, top + i * 10, wrong ? LogicUi.BAD : live ? LogicUi.TEXT : LogicUi.TEXT_DIM, false);
		}
	}

	/** Les vingt-sept morceaux du cube ; le repère ambre : assez pour disparaître. */
	private void bar(GuiGraphicsExtractor g, int x, int y, int accent, double time) {
		int width = W - 16;
		LogicUi.well(g, x, y, width, BAR_H);
		for (int i = 0; i < CUBES; i++) {
			int from = x + 3 + i * (width - 5) / CUBES, to = x + 3 + (i + 1) * (width - 5) / CUBES - 2;
			boolean lit = shown * CUBES > i + 0.02, next = !phase.on() && phase != Phase.STARVED && !lit && shown * CUBES > i - 0.98;
			int pulse = (int) (90 + 80 * Math.sin(time * 5));
			g.fill(from, y + 2, to, y + BAR_H - 2, lit ? accent : 0xFF1B2025);
			if (lit) {
				g.fill(from, y + 2, to, y + 3, 0x90FFFFFF);
				g.fill(from, y + 2, from + 1, y + BAR_H - 2, 0x50FFFFFF);
				g.fill(from, y + BAR_H - 4, to, y + BAR_H - 2, 0x40000000);
			} else if (next) {
				g.fill(from, y + 2, to, y + BAR_H - 2, pulse << 24 | accent & 0xFFFFFF);
			}
		}
		int mark = x + 2 + (int) Math.round((width - 5) * CloakBlockEntity.START);
		g.fill(mark, y - 2, mark + 1, y + BAR_H + 2, LogicUi.AMBER);
		g.fill(mark - 1, y - 2, mark + 2, y - 1, LogicUi.AMBER);
		g.fill(mark - 1, y + BAR_H + 1, mark + 2, y + BAR_H + 2, LogicUi.AMBER);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	// ---------------------------------------------------------------- souris

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (received && event.button() == 0 && LogicUi.inside(leftPos + LEFT, topPos + POWER_Y, W - 16, PowerSwitch.HEIGHT, event.x(), event.y())) {
			on = !on;
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			ClientBlockScreens.send(menu.containerId, CommonConfig.ENABLED, new ConfigValue.Bool(on));
			return true;
		}
		if (event.button() == 0 && LogicUi.inside(leftPos + SHIP_X, topPos + TOP, ShipHologram.W, ShipHologram.H, event.x(), event.y())) {
			dragging = true;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			turn += dx * 0.02;
			tilt = Mth.clamp(tilt + dy * 0.02, -0.6, 1.4);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		return super.mouseReleased(event);
	}
}
