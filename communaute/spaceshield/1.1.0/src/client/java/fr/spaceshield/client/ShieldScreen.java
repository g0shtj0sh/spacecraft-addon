package fr.spaceshield.client;

import com.spacecraft.client.logic.ClientBlockScreens;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.CommonConfig;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.ship.ShipEntity;
import fr.spaceshield.ShieldBlockEntity;
import fr.spaceshield.ShieldBlockEntity.Phase;
import fr.spaceshield.ShieldMenu;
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

/** L'écran du générateur : le vaisseau en hologramme dans sa bulle, l'intégrité en grand, ce que ça coûte, et le bouton allumer. */
public final class ShieldScreen extends AbstractContainerScreen<ShieldMenu> implements ClientBlockScreens.StateListener {
	private static final int W = 280, H = 182, LEFT = 8, TOP = 20, CARD_X = 166, CARD_W = 106, BAR_Y = 138, BAR_H = 13, POWER_Y = 157;
	private static final int SLOTS = 43, SLOT = 6;
	private static final String GUI = "gui.spaceshield.";

	private boolean received, on, built = true, bad;
	private int kw, points, capacity = 1, blocks, share, seconds;
	private Phase phase = Phase.OFF;
	private String status = "";
	private double shown = -1, flash;
	private @Nullable ShipHologram hologram;
	private int shipId = -1;
	/** L'angle du vaisseau : il tourne tout seul, et suit la souris quand on le fait glisser. */
	private double turn = 0.7, tilt = 0.38;
	private boolean dragging;
	private long last;

	public ShieldScreen(ShieldMenu menu, Inventory inventory, Component title) {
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
		received = true;
		on = state.getBooleanOr(BlockConfigService.ENABLED, false);
		built = state.getBooleanOr(BlockConfigService.FUNCTIONAL, true);
		CompoundTag custom = state.getCompoundOrEmpty(BlockConfigService.CUSTOM);
		status = custom.getStringOr(BlockConfigService.STATUS, "");
		bad = custom.getBooleanOr(BlockConfigService.STATUS_BAD, false);
		kw = custom.getIntOr(ShieldBlockEntity.KW, 0);
		int before = points;
		points = custom.getIntOr(ShieldBlockEntity.POINTS, 0);
		if (points < before - capacity / 200 && on && phase != Phase.OFF && phase != Phase.STARVED) {
			flash = 1; // un coup vient de tomber
		}
		capacity = Math.max(1, custom.getIntOr(ShieldBlockEntity.CAPACITY, 1));
		blocks = custom.getIntOr(ShieldBlockEntity.BLOCKS, 0);
		share = custom.getIntOr(ShieldBlockEntity.SHARE, 0);
		seconds = custom.getIntOr(ShieldBlockEntity.SECONDS, 0);
		phase = Phase.values()[Mth.clamp(custom.getIntOr(ShieldBlockEntity.PHASE, 0), 0, Phase.values().length - 1)];
		int id = custom.getIntOr(ShieldBlockEntity.SHIP, -1);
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
			String size = Component.translatable(GUI + "blocks", number(blocks)).getString();
			g.text(font, size, x + W - 8 - font.width(size), y + 5, LogicUi.TEXT_DIM, false);
		}
		if (!received) {
			return;
		}
		long now = Util.getMillis();
		double dt = last == 0 ? 0 : Math.min(0.1, (now - last) / 1000.0), goal = (double) points / capacity;
		last = now;
		flash = Math.max(0, flash - dt * 2.2);
		shown = shown < 0 ? goal : shown + (goal - shown) * (1 - Math.exp(-dt * 9));
		if (Math.abs(goal - shown) < 0.004) {
			shown = goal;
		}
		if (!dragging) {
			turn += dt * 0.35;
		}
		int tint = Shields.tint(shown), strong = 0xFF000000 | tint;

		picture(g, x + LEFT, y + TOP, tint, now / 1000.0);
		integrity(g, x + CARD_X, y + TOP, strong);
		card(g, x + CARD_X, y + 65, "points", number(points) + " / " + number(capacity), LogicUi.AMBER, strong, -1);
		card(g, x + CARD_X, y + 88, "share", share + " %", share >= 100 ? LogicUi.GOOD : share > 0 ? LogicUi.AMBER : LogicUi.TEXT_DIM, strong, share / 100.0);
		card(g, x + CARD_X, y + 111, "power", kw + " kW", phase == Phase.STARVED ? LogicUi.BAD : LogicUi.AMBER, strong, -1);
		bar(g, x + LEFT, y + BAR_Y, strong, now / 1000.0);
		if (LogicUi.inside(x + LEFT, y + BAR_Y, W - 16, BAR_H, mouseX, mouseY)) {
			g.setTooltipForNextFrame(font, Component.translatable(GUI + "half"), mouseX, mouseY);
		}
		PowerSwitch.draw(g, font, x + LEFT, y + POWER_Y, W - 16, on, LogicUi.inside(x + LEFT, y + POWER_Y, W - 16, PowerSwitch.HEIGHT, mouseX, mouseY),
			Component.translatable(GUI + (on ? "switch.on" : "switch.off")));
	}

	private static String number(int value) {
		return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
	}

	/** L'hologramme, avec l'état du bouclier écrit dessous. */
	private void picture(GuiGraphicsExtractor g, int x, int y, int tint, double time) {
		int w = ShipHologram.W, h = ShipHologram.H;
		boolean wrong = !built || bad, live = built && phase != Phase.OFF;
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, LogicUi.EDGE_LIGHT);
		if (hologram != null) {
			hologram.draw(g, x, y, new ShipHologram.View(turn, tilt, built ? phase : Phase.OFF, shown, tint, Shields.cracks(shown), time, flash, -1));
		} else {
			g.fill(x, y, x + w, y + h, 0xFF0D1115);
		}
		// Quatre équerres, comme un viseur.
		int edge = wrong ? LogicUi.BAD : live ? 0xFF000000 | tint : LogicUi.TEXT_DIM;
		for (int corner = 0; corner < 4; corner++) {
			int cx = (corner & 1) == 0 ? x + 3 : x + w - 4, cy = corner < 2 ? y + 3 : y + h - 4, sx = (corner & 1) == 0 ? 1 : -1, sy = corner < 2 ? 1 : -1;
			g.fill(Math.min(cx, cx + sx * 6), cy, Math.max(cx, cx + sx * 6) + 1, cy + 1, edge);
			g.fill(cx, Math.min(cy, cy + sy * 6), cx + 1, Math.max(cy, cy + sy * 6) + 1, edge);
		}
		String key = !built ? GUI + "unbuilt" : on && !status.isEmpty() ? status : GUI + "off";
		List<FormattedCharSequence> lines = font.split(Component.translatable(key), w - 24);
		boolean timed = on && built && seconds > 0;
		int rows = Math.min(2, lines.size()) + (timed ? 1 : 0), top = y + h - 6 - rows * 10;
		g.fillGradient(x, top - 12, x + w, top - 2, 0x000D1115, 0xC80D1115);
		g.fill(x, top - 2, x + w, y + h, 0xC80D1115);
		g.fill(x + 8, top + 2, x + 13, top + 7, wrong ? (int) (time * 3) % 2 == 0 ? LogicUi.BAD : 0xFF6B2C22 : on ? 0xFF000000 | tint : 0xFF4A525B);
		for (int i = 0; i < Math.min(2, lines.size()); i++) {
			g.text(font, lines.get(i), x + 17, top + i * 10, wrong ? LogicUi.BAD : on ? LogicUi.TEXT : LogicUi.TEXT_DIM, false);
		}
		if (timed) {
			g.text(font, Component.translatable(GUI + (phase == Phase.BROKEN ? "restart" : "full"), seconds), x + 17, top + (rows - 1) * 10, LogicUi.TEXT_DIM, false);
		}
	}

	private void frame(GuiGraphicsExtractor g, int x, int y, int h, int accent) {
		LogicUi.well(g, x, y, CARD_W, h);
		g.fill(x, y, x + 2, y + h, accent);
	}

	/** L'intégrité en très grand. */
	private void integrity(GuiGraphicsExtractor g, int x, int y, int tint) {
		boolean live = built && phase != Phase.OFF;
		int color = !live ? LogicUi.TEXT_DIM : phase == Phase.BROKEN ? LogicUi.BAD : flash > 0.6 ? 0xFFFFFFFF : tint;
		frame(g, x, y, 42, live ? color : LogicUi.EDGE_LIGHT);
		g.text(font, Component.translatable(GUI + "integrity"), x + 7, y + 4, LogicUi.TEXT_DIM, false);
		String big = String.valueOf((int) Math.ceil(shown * 100 - 0.05));
		int shake = flash > 0.5 ? (int) (flash * 20) % 3 - 1 : 0;
		g.pose().pushMatrix();
		g.pose().translate(x + 7 + shake, y + 16);
		g.pose().scale(3, 3);
		g.text(font, big, 0, 0, color, false);
		g.pose().popMatrix();
		g.text(font, "%", x + 9 + font.width(big) * 3, y + 30, color, false);
	}

	/** Une petite fiche : le nom, la valeur dessous, et une jauge fine quand {@code part} n'est pas négatif. */
	private void card(GuiGraphicsExtractor g, int x, int y, String key, String value, int color, int tint, double part) {
		frame(g, x, y, 21, built && phase != Phase.OFF ? tint : LogicUi.EDGE_LIGHT);
		g.text(font, LogicUi.trim(font, Component.translatable(GUI + key).getString(), CARD_W - 12), x + 7, y + 2, LogicUi.TEXT_DIM, false);
		g.text(font, value, x + 7, y + 11, color, false);
		if (part >= 0) {
			int left = x + 42, width = CARD_W - 48;
			g.fill(left, y + 13, left + width, y + 17, LogicUi.EDGE_DARK);
			g.fill(left, y + 13, left + (int) Math.round(width * Mth.clamp(part, 0, 1)), y + 17, color);
		}
	}

	/** La grande jauge en cases, avec le repère de la moitié : au-dessus, le bouclier arrête tout. */
	private void bar(GuiGraphicsExtractor g, int x, int y, int tint, double time) {
		LogicUi.well(g, x, y, W - 16, BAR_H);
		int left = x + 3, hot = 0xFF000000 | mix(tint, 0xFFFFFF, 0.35 + 0.65 * flash);
		boolean charging = phase == Phase.CHARGING;
		for (int i = 0; i < SLOTS; i++) {
			double full = Mth.clamp(shown * SLOTS - i, 0, 1);
			int px = left + i * SLOT;
			g.fill(px, y + 2, px + SLOT - 1, y + BAR_H - 2, 0xFF1B2025);
			if (full <= 0) {
				continue;
			}
			// Pendant la charge, un reflet remonte la jauge.
			double wave = charging ? Math.max(0, 1 - Math.abs(i - time * 26 % (SLOTS + 16)) / 4) : 0;
			int color = wave > 0 ? 0xFF000000 | mix(tint, 0xFFFFFF, 0.55 * wave) : tint;
			g.fill(px, y + 2, px + SLOT - 1, y + BAR_H - 2, (int) (255 * (0.35 + 0.65 * full)) << 24 | color & 0xFFFFFF);
			g.fill(px, y + 2, px + SLOT - 1, y + 3, hot);
			g.fill(px, y + BAR_H - 4, px + SLOT - 1, y + BAR_H - 2, 0x40000000);
		}
		int half = left + SLOTS * SLOT / 2 - 1;
		g.fill(half, y - 2, half + 1, y + BAR_H + 2, LogicUi.AMBER);
		g.fill(half - 1, y - 2, half + 2, y - 1, LogicUi.AMBER);
		g.fill(half - 1, y + BAR_H + 1, half + 2, y + BAR_H + 2, LogicUi.AMBER);
	}

	private static int mix(int from, int to, double part) {
		int out = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int a = from >> shift & 255, b = to >> shift & 255;
			out |= (int) Math.round(a + (b - a) * Math.min(1, part)) << shift;
		}
		return out;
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
		if (event.button() == 0 && overShip(event.x(), event.y())) {
			dragging = true;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	private boolean overShip(double x, double y) {
		return LogicUi.inside(leftPos + LEFT, topPos + TOP, ShipHologram.W, ShipHologram.H, x, y);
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
