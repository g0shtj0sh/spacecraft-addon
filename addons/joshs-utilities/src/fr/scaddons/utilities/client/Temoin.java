package fr.scaddons.utilities.client;
import com.spacecraft.client.hud.ModHud;
import com.spacecraft.client.remote.ClientRemoteView;
import fr.scaddons.utilities.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Témoin de bord du bouclier : un petit panneau au bord droit de l'écran, tant qu'on est assis dans un vaisseau qui en a un. */
final class Temoin {
    private Temoin() { }
    private static final int L = 98, H = 42, FOND = 0xD022262B, TRAIT = 0xFF434A53, GRIS = 0xFF8D97A1; private static final int[] LARGEURS = {9, 9, 9, 9, 7, 5, 3}, FELURE = {4, 5, 4, 3, 4, 5, 4};
    private static Envois.Temoin dit; private static long recu;
    static void recevoir(Envois.Temoin t) { dit = t; recu = System.nanoTime(); }
    static void oublier() { dit = null; }
    static void dessiner(GuiGraphicsExtractor g) {
        Minecraft m = Minecraft.getInstance(); Envois.Temoin t = dit; if (t == null || Effets.secondes(recu) > 1.6 || m.player == null || m.player.getRootVehicle().getId() != t.vaisseau() || m.gui.hud.isHidden() || ModHud.hidden() || ClientRemoteView.isViewing()) return;
        int e = Math.clamp(t.etat(), 0, 7), c = Ecran.couleur(e), a = g.guiWidth() - L - 6, b = g.guiHeight() / 2 - H / 2; double v = e == BouclierEntite.ROMPU || e == BouclierEntite.HORS_LIGNE ? 0 : t.part() / 100.0; boolean bat = e == BouclierEntite.FAIBLE && (System.nanoTime() / 400_000_000L & 1) == 0;
        g.fill(a, b, a + L, b + H, FOND); g.fill(a, b, a + L, b + 1, TRAIT); g.fill(a, b + H - 1, a + L, b + H, TRAIT); g.fill(a + L - 1, b, a + L, b + H, TRAIT); g.fill(a, b, a + 2, b + H, c);
        var p = g.pose(); p.pushMatrix(); p.translate(a + 8, b + 6); p.scale(1.5F, 1.5F); int plein = c & 0xFFFFFF | (bat ? 0xC0 : 0x66) << 24; for (int j = 0; j < 7; j++) { int l = LARGEURS[j], x = (9 - l) / 2; for (int i = 0; i < l; i++) if (e != BouclierEntite.ROMPU || x + i != FELURE[j]) g.fill(x + i, j, x + i + 1, j + 1, i == 0 || i == l - 1 || j == 0 || j == 6 ? c : plein); } p.popMatrix();
        g.text(m.font, Ecran.mot("bord." + e), a + 26, b + 7, c == GRIS ? Ecran.BLANC : c, false); int n = 12, w = 82; g.fill(a + 8, b + 20, a + 8 + w, b + 29, TRAIT); g.fill(a + 9, b + 21, a + 7 + w, b + 28, Ecran.CASE); for (int i = 0; i < n; i++) g.fill(a + 10 + i * (w - 3) / n, b + 22, a + 9 + (i + 1) * (w - 3) / n, b + 27, i < v * n - 1e-6 ? c : Ecran.SOMBRE);
        Component d = switch (e) { case BouclierEntite.CHOC -> Ecran.mot("bord.choc", Math.max(1, t.perte()), Ecran.mot("cote." + Proue.COTES[Math.clamp(t.cote(), 0, 5)])); case BouclierEntite.ROMPU -> Ecran.mot("bord.retour", t.secondes()); case BouclierEntite.RECHARGE -> Ecran.mot("bord.pleine", t.secondes()); case BouclierEntite.HORS_LIGNE -> Ecran.mot("bord.courant"); case BouclierEntite.VEILLE -> Ecran.mot("bord.veille"); case BouclierEntite.COUPE -> Ecran.mot("bord.coupe"); default -> Component.literal(t.part() + " %"); };
        g.text(m.font, d, a + 8, b + 31, GRIS, false);
    }
}
