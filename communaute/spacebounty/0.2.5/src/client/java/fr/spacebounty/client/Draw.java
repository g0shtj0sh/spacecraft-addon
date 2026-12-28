package fr.spacebounty.client;

import com.spacecraft.client.logic.LogicUi;
import fr.spacebounty.SpaceBounty;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Les petits dessins communs au menu et à l'écran de jeu. */
final class Draw {
	static final int HOLO = 0xFF54B9FF, INK = 0xFF17191D;

	private Draw() {
	}

	static Component tr(String key, Object... args) {
		return Component.translatable("gui.spacebounty." + key, args);
	}

	static String money(long value, String currency) {
		return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value).replace('\u202F', ' ').replace('\u00A0', ' ') + " " + currency;
	}

	static void image(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int texW, int texH, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, gui(name), x, y, 0, 0, w, h, texW, texH, texW, texH, color);
	}

	private static Identifier gui(String name) {
		return SpaceBounty.id("textures/gui/" + name + ".png");
	}

	/** Le visage d'un joueur dans un cadre. */
	static void face(GuiGraphicsExtractor g, UUID id, int x, int y, int size, int edge) {
		var skin = Skins.of(id).body().texturePath();
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, edge);
		g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 8, 8, size, size, 8, 8, 64, 64);
		g.blit(RenderPipelines.GUI_TEXTURED, skin, x, y, 40, 8, size, size, 8, 8, 64, 64);
	}

	static void scaled(GuiGraphicsExtractor g, Font font, String text, int x, int y, float scale, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.text(font, text, 0, 0, color, false);
		g.pose().popMatrix();
	}

	/** Un dessin tourné autour de son centre. */
	static void turned(GuiGraphicsExtractor g, String name, float cx, float cy, int size, float angle, int color) {
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate(angle);
		g.pose().translate(-size / 2F, -size / 2F);
		image(g, name, 0, 0, size, size, size, size, color);
		g.pose().popMatrix();
	}

	/** Quatre coins de visée. */
	static void corners(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		for (int i = 0; i < 4; i++) {
			int x = i % 2 == 0 ? x0 : x1 - 7, y = i < 2 ? y0 : y1 - 1;
			g.fill(x, y, x + 7, y + 1, color);
			int cx = i % 2 == 0 ? x0 : x1 - 1, cy = i < 2 ? y0 : y1 - 7;
			g.fill(cx, cy, cx + 1, cy + 7, color);
		}
	}

	static int fade(int color, float alpha) {
		return (int) ((color >>> 24) * Math.clamp(alpha, 0F, 1F)) << 24 | color & 0xFFFFFF;
	}

	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int bar) {
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF17191D);
		g.fill(x, y, x + w, y + h, LogicUi.EDGE_LIGHT);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, LogicUi.PANEL);
		g.fill(x, y, x + 2, y + h, bar);
	}
}
