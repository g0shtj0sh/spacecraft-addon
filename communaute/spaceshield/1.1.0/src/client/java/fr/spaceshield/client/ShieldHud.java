package fr.spaceshield.client;

import com.spacecraft.client.hud.HudPalette;
import com.spacecraft.client.ship.PilotView;
import com.spacecraft.ship.ShipEntity;
import fr.spaceshield.ShieldBlockEntity.Phase;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** L'intégrité du bouclier dans le cockpit, juste sous le panneau du vaisseau. */
public final class ShieldHud {
	private static final String GUI = "gui.spaceshield.hud";
	private static final int GAP = 4, SLOTS = 20;

	private ShieldHud() {
	}

	/** Le bouclier puis le camouflage, l'un sous l'autre, s'ils sont à bord. */
	public static void all(GuiGraphicsExtractor g, Font font, int x, int y) {
		CloakHud.draw(g, font, x, draw(g, font, x, y));
	}

	/** Rend le bas du panneau. */
	private static int draw(GuiGraphicsExtractor g, Font font, int x, int y) {
		ShipEntity ship = PilotView.commandedShip();
		Shields.Shield shield = ship == null ? null : Shields.of(ship);
		if (shield == null) {
			return y;
		}
		Phase phase = shield.phase();
		y += GAP;
		HudPalette.panel(g, font, x, y, HudPalette.panelHeight(2), Component.translatable(GUI));
		double charge = phase == Phase.OFF ? 0 : shield.charge;
		boolean bad = phase == Phase.BROKEN || phase == Phase.STARVED;
		int tint = 0xFF000000 | Shields.tint(charge);
		String percent = (int) Math.ceil(charge * 100 - 0.05) + " %";
		int px = x + HudPalette.PADDING, right = x + HudPalette.WIDTH - HudPalette.PADDING, row = y + HudPalette.TITLE + HudPalette.PADDING;
		g.text(font, percent, right - font.width(percent), row, phase == Phase.OFF ? HudPalette.LABEL : charge <= 0 ? HudPalette.BAD : tint, false);
		// Une jauge en vingt cases, qui se vident une à une.
		int slot = 5;
		for (int i = 0; i < SLOTS; i++) {
			boolean full = charge * SLOTS > i + 0.02;
			g.fill(px + i * slot, row + 1, px + i * slot + slot - 1, row + 7, full ? tint : HudPalette.TRACK);
		}
		Component said = phase != Phase.OFF && Cloaks.cloaked(ship) ? Component.translatable(GUI + ".cloaked") : switch (phase) {
			case OFF -> Component.translatable(GUI + ".off");
			case UP -> Component.translatable(GUI + ".up");
			case CHARGING -> Component.translatable(GUI + ".charging");
			case BROKEN -> Component.translatable(GUI + ".broken", shield.seconds());
			case STARVED -> Component.translatable(GUI + ".power");
		};
		g.text(font, said, px, row + HudPalette.ROW + 1, bad ? HudPalette.BAD : HudPalette.LABEL, false);
		return y + HudPalette.panelHeight(2);
	}
}
