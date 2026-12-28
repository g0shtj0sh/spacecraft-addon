package fr.spaceaddition.client;

import com.spacecraft.client.hud.HudPalette;
import com.spacecraft.client.ship.PilotView;
import com.spacecraft.ship.ShipEntity;
import fr.spaceaddition.cloak.CloakBlockEntity;
import fr.spaceaddition.cloak.CloakBlockEntity.Phase;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/** Le camouflage dans le cockpit : la réserve, et le temps d'invisibilité qui reste. */
public final class CloakHud {
	private static final String GUI = "gui.spaceshield.cloak.hud";
	private static final int GAP = 4, SLOTS = 20, SLOT = 5, GREEN = 0xFF5CE6B4;

	private CloakHud() {
	}

	public static void draw(GuiGraphicsExtractor g, Font font, int x, int y) {
		ShipEntity ship = PilotView.commandedShip();
		Cloaks.Cloak cloak = ship == null ? null : Cloaks.of(ship);
		if (cloak == null) {
			return;
		}
		Phase phase = cloak.phase();
		y += GAP;
		HudPalette.panel(g, font, x, y, HudPalette.panelHeight(2), Component.translatable(GUI));
		int left = cloak.seconds(), px = x + HudPalette.PADDING, right = x + HudPalette.WIDTH - HudPalette.PADDING, row = y + HudPalette.TITLE + HudPalette.PADDING;
		boolean ending = phase.on() && left <= 5 && Util.getMillis() / 250 % 2 == 0, bad = phase == Phase.SEEN || phase == Phase.STARVED;
		int tint = ending || phase == Phase.SEEN ? HudPalette.BAD : phase.on() || phase == Phase.READY ? GREEN : cloak.charge >= CloakBlockEntity.START ? 0xFF3FA583 : HudPalette.LABEL;
		String big = phase.on() ? left + " s" : (int) Math.floor(cloak.charge * 100 + 0.05) + " %";
		g.text(font, big, right - font.width(big), row, tint, false);
		for (int i = 0; i < SLOTS; i++) {
			g.fill(px + i * SLOT, row + 1, px + i * SLOT + SLOT - 1, row + 7, cloak.charge * SLOTS > i + 0.02 ? tint : HudPalette.TRACK);
		}
		if (!phase.on()) {
			// Le repère : assez pour disparaître.
			int mark = px + (int) (SLOTS * CloakBlockEntity.START) * SLOT - 1;
			g.fill(mark, row - 1, mark + 1, row + 9, HudPalette.AMBER);
		}
		Component said = switch (phase) {
			case CLOAKED -> Component.translatable(GUI + ".cloaked");
			case SEEN -> Component.translatable(GUI + ".seen");
			case STARVED -> Component.translatable(GUI + ".power");
			case RECHARGING -> Component.translatable(GUI + ".recharging", left);
			default -> Component.translatable(GUI + ".ready");
		};
		g.text(font, said, px, row + HudPalette.ROW + 1, bad ? HudPalette.BAD : phase == Phase.CLOAKED ? GREEN : HudPalette.LABEL, false);
	}
}
