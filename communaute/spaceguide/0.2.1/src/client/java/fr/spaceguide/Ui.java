package fr.spaceguide;

import com.spacecraft.client.logic.LogicUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** L'interface des menus GPS et Groupe : on se sert des outils de SpaceCraft, pour avoir exactement le même style. */
final class Ui {
	static final int INSET = LogicUi.PANEL_INSET, ROW_ALT = LogicUi.ROW_ALT, ROW_HOVER = LogicUi.ROW_HOVER, EDGE = LogicUi.EDGE_LIGHT, DARK = LogicUi.EDGE_DARK,
		AMBER = LogicUi.AMBER, AMBER_DIM = LogicUi.AMBER_DIM, TEXT = LogicUi.TEXT, DIM = LogicUi.TEXT_DIM;
	/** Hauteur de l'en-tête, avec l'espace en dessous. */
	static final int HEADER = 20, ROW = 11, BUTTON = 12;

	private Ui() {
	}

	/** Le panneau avec son titre ambre et, à droite, une petite info grise. */
	static void window(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String title, String info) {
		LogicUi.panel(g, x, y, w, h);
		LogicUi.header(g, x, y, w);
		int right = font.width(info);
		g.text(font, info, x + w - 8 - right, y + 5, DIM, false);
		g.text(font, LogicUi.trim(font, title, w - 24 - right), x + 8, y + 5, AMBER, false);
	}

	static void well(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		LogicUi.well(g, x, y, w, h);
	}

	/** Le fond d'une ligne de liste : une sur deux plus claire, ambre foncé si elle est choisie. */
	static void row(GuiGraphicsExtractor g, int x, int y, int w, int h, int index, boolean chosen, boolean hover) {
		g.fill(x, y, x + w, y + h, chosen ? AMBER_DIM : hover ? ROW_HOVER : index % 2 == 0 ? INSET : ROW_ALT);
	}

	static void button(GuiGraphicsExtractor g, Font font, String label, int x, int y, int w, int mouseX, int mouseY) {
		LogicUi.button(g, font, x, y, w, BUTTON, Component.literal(label), mouseX, mouseY, false, true);
	}

	static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	static void click() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}
}
