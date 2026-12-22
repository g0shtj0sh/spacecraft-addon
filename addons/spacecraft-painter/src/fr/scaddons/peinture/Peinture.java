package fr.scaddons.peinture;

import fr.scaddons.socle.verre.PaintColor;
import fr.scaddons.socle.Canal;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Une peinture = couleur 0xRRGGBB + matériau, ou AUCUNE. Rangée dans l'entier des marques du Core :
 * - une des 16 couleurs d'origine en standard : canal PEINTURE = 1..16, exactement comme avant la 0.7
 *   (les anciens mondes, plans et addons 0.6 la lisent) ;
 * - sinon : PEINTURE = 17 + matériau % 15, MATIERE_HAUT = matériau / 15, COULEUR_LIBRE = la couleur.
 *   Un Painter 0.6 y voit « pas de peinture » (17+ inconnu) et garde l'entier tel quel.
 */
public record Peinture(boolean peinte, int rvb, Materiau materiau) {
    public static final Peinture AUCUNE = new Peinture(false, 0xFFFFFF, Materiau.STANDARD);
    private static final int LIBRE = 17, PAS = 15;

    public static Peinture de(int rvb, Materiau m) {
        return new Peinture(true, rvb & 0xFFFFFF, m);
    }

    public static Peinture de(PaintColor c) {
        return c == PaintColor.NONE ? AUCUNE : de(c.argb(), Materiau.STANDARD);
    }

    public int argb() {
        return 0xFF000000 | rvb;
    }

    // ---------- marques ----------

    /** Couleur ARGB d'une marque, ou -1 si le bloc n'est pas peint (appelé à chaque bloc rendu : aucun objet créé). */
    public static int argb(int marques) {
        int p = Canal.PEINTURE.lire(marques);
        return p == 0 ? -1 : p < LIBRE ? PaintColor.byOrdinal(p).argb() : 0xFF000000 | Canal.COULEUR_LIBRE.lire(marques);
    }

    /** Matériau d'une marque (STANDARD si inconnu : la couleur reste juste). */
    public static Materiau materiau(int marques) {
        int p = Canal.PEINTURE.lire(marques);
        if (p < LIBRE) return Materiau.STANDARD;
        Materiau m = Materiau.parNumero(p - LIBRE + PAS * Canal.MATIERE_HAUT.lire(marques));
        return m == null ? Materiau.STANDARD : m;
    }

    public static Peinture lire(int marques) {
        return Canal.PEINTURE.lire(marques) == 0 ? AUCUNE : de(argb(marques), materiau(marques));
    }

    /** L'entier des marques avec cette peinture ; les autres canaux ne changent pas. */
    public int ecrire(int marques) {
        PaintColor c = materiau == Materiau.STANDARD ? exacte() : null;
        int p = !peinte ? 0 : c != null ? c.ordinal() : LIBRE + materiau.ordinal() % PAS;
        marques = Canal.PEINTURE.ecrire(marques, p);
        marques = Canal.COULEUR_LIBRE.ecrire(marques, p < LIBRE ? 0 : rvb);
        return Canal.MATIERE_HAUT.ecrire(marques, p < LIBRE ? 0 : materiau.ordinal() / PAS);
    }

    // ---------- les 16 couleurs d'origine ----------

    /** La couleur d'origine identique, ou null. */
    public PaintColor exacte() {
        if (!peinte) return PaintColor.NONE;
        for (PaintColor c : PaintColor.values()) if (c != PaintColor.NONE && (c.argb() & 0xFFFFFF) == rvb) return c;
        return null;
    }

    /** La couleur d'origine la plus proche (état des vitres : ce que voit un Painter 0.6). */
    public PaintColor proche() {
        if (!peinte) return PaintColor.NONE;
        PaintColor best = PaintColor.WHITE;
        long min = Long.MAX_VALUE;
        for (PaintColor c : PaintColor.values()) {
            if (c == PaintColor.NONE) continue;
            int r = (c.argb() >> 16 & 255) - (rvb >> 16 & 255), v = (c.argb() >> 8 & 255) - (rvb >> 8 & 255), b = (c.argb() & 255) - (rvb & 255);
            long d = 3L * r * r + 6L * v * v + (long) b * b;
            if (d < min) {
                min = d;
                best = c;
            }
        }
        return best;
    }

    // ---------- texte ----------

    public static String hex(int rvb) {
        return String.format(Locale.ROOT, "#%06X", rvb & 0xFFFFFF);
    }

    /** « Rouge », « #D9480F · Chromé », « Sans peinture ». */
    public MutableComponent nom() {
        PaintColor c = exacte();
        MutableComponent t = c != null ? Component.translatable("color.sc_painter." + c.getSerializedName()) : Component.literal(hex(rvb));
        if (peinte) t.withColor(rvb);
        if (materiau != Materiau.STANDARD) t = Component.empty().append(t).append(" · ").append(materiau.nom());
        return t;
    }

    /** « #D9480F », « D9480F », « red », « none » ; null si illisible. */
    public static Peinture couleur(String s) {
        PaintColor c = PaintColor.byId(s.toLowerCase(Locale.ROOT));
        if (c != null) return de(c);
        String h = s.startsWith("#") ? s.substring(1) : s;
        return h.matches("[0-9a-fA-F]{6}") ? de(Integer.parseInt(h, 16), Materiau.STANDARD) : null;
    }
}
