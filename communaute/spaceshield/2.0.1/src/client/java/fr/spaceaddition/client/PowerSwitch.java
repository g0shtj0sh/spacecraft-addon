package fr.spaceaddition.client;

import com.spacecraft.client.logic.LogicUi;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** La grande barre « Allumé / Éteint » de nos écrans. */
final class PowerSwitch {
	static final int HEIGHT = 18;

	private PowerSwitch() {
	}

	static void draw(GuiGraphicsExtractor g, Font font, int x, int y, int width, boolean on, boolean over, Component name) {
		g.fill(x - 1, y - 1, x + width + 1, y + HEIGHT + 1, over ? LogicUi.AMBER : on ? LogicUi.GOOD : LogicUi.EDGE_LIGHT);
		g.fill(x, y, x + width, y + HEIGHT, on ? 0xFF243327 : LogicUi.PANEL_INSET);
		g.text(font, name, x + 8, y + 5, on ? LogicUi.GOOD : LogicUi.TEXT, false);
		int sx = x + width - 36, sy = y + 4;
		g.fill(sx, sy, sx + 28, sy + 10, LogicUi.EDGE_DARK);
		g.fill(sx + 1, sy + 1, sx + 27, sy + 9, on ? 0xFF3E7A36 : 0xFF3A4047);
		int knob = on ? sx + 16 : sx;
		g.fill(knob, sy - 1, knob + 12, sy + 11, LogicUi.EDGE_DARK);
		g.fill(knob + 1, sy, knob + 11, sy + 10, 0xFFC9CED4);
		g.fill(knob + 1, sy + 8, knob + 11, sy + 10, 0xFF8E969F);
	}
}
