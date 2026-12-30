package fr.scaddons.creatif.client.depanneur;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Dessine les affichages plats, dans le repère courant. */
final class Peinture {
	private Peinture() {}

	static void peindre(GuiGraphicsExtractor g, Font police, List<Dessin.Op> ops) {
		for (Dessin.Op o : ops) switch (o) {
			case Dessin.Rect r -> g.fill(Math.round(r.x()), Math.round(r.y()), Math.round(r.x() + r.l()), Math.round(r.y() + r.h()), r.argb());
			case Dessin.Mot m -> {
				g.pose().pushMatrix();
				g.pose().translate(m.x(), m.y());
				g.pose().scale(m.echelle(), m.echelle());
				g.text(police, m.texte(), 0, 0, m.argb(), m.ombre());
				g.pose().popMatrix();
			}
			case Dessin.Icone i -> icone(g, i);
		}
	}

	private static void icone(GuiGraphicsExtractor g, Dessin.Icone i) {
		String[] lignes = Dessin.ICONES.get(i.nom());
		g.pose().pushMatrix();
		g.pose().translate(i.x(), i.y());
		g.pose().scale(i.taille() / 9, i.taille() / 9);
		for (int y = 0; y < 9; y++) for (int x = 0; x < 9; x++) {
			char c = lignes[y].charAt(x);
			if (c != '.') g.fill(x, y, x + 1, y + 1, c == '2' ? Dessin.CYAN : i.argb());
		}
		g.pose().popMatrix();
	}
}
