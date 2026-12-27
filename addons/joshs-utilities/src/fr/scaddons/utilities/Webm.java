package fr.scaddons.utilities;

import java.io.IOException;
import java.util.Arrays;

/**
 * Un fichier WebM qui ne contient que du son Opus, tel que YouTube le donne : où commence chaque paquet, et à quel moment il se joue. Aucune classe du jeu ici.
 * Le fichier vient d'internet : toute longueur est vérifiée, un fichier abîmé est refusé au lieu d'être lu de travers.
 */
public final class Webm {
    private static final int SEGMENT = 0x18538067, CLUSTER = 0x1F43B675, TEMPS = 0xE7, BLOC = 0xA3, GROUPE = 0xA0, BLOC_GROUPE = 0xA1, PISTES = 0x1654AE6B, PISTE = 0xAE, CODEC = 0x86, ENTETE = 0x1A45DFA3, PAQUETS_MAX = 2_000_000;
    final byte[] o; private int[] debut = new int[4096], taille = new int[4096], quand = new int[4096]; private int n, cluster; private boolean opus;

    public Webm(byte[] o) throws IOException {
        this.o = o; if (o.length < 64 || (int) id(new int[]{0}, o.length) != ENTETE) throw new IOException("pas un fichier WebM"); parcourir(0, o.length, 0);
        if (!opus || n == 0) throw new IOException("aucun son Opus");
    }
    public int paquets() { return n; }
    public byte[] paquet(int i) { return Arrays.copyOfRange(o, debut[i], debut[i] + taille[i]); }
    /** Le moment du paquet, en millisecondes. */
    public int moment(int i) { return quand[i]; }
    public int duree() { return quand[n - 1] + 20; }
    /** Le dernier paquet qui commence à ce moment ou avant. */
    public int trouver(int ms) { int i = Arrays.binarySearch(quand, 0, n, ms); return Math.clamp(i >= 0 ? i : -i - 2, 0, n - 1); }

    private void parcourir(int p, int fin, int niveau) throws IOException {
        int[] q = {p};
        while (q[0] < fin) {
            int cle = (int) id(q, fin); long l = longueur(q, fin); int a = q[0], b = l < 0 ? fin : (int) Math.min(fin, a + l); if (l >= 0 && a + l > fin && cle != SEGMENT && cle != CLUSTER) return;      // coupé net à la fin : on garde ce qui est entier
            switch (cle) {
                case SEGMENT, PISTES, PISTE, GROUPE, CLUSTER -> { if (niveau > 4) throw new IOException("WebM trop profond"); parcourir(a, b, niveau + 1); }
                case CODEC -> { if (!"A_OPUS".equals(new String(o, a, b - a, java.nio.charset.StandardCharsets.US_ASCII).replace("\0", ""))) throw new IOException("ce n'est pas de l'Opus"); opus = true; }
                case TEMPS -> { long t = 0; for (int i = a; i < b; i++) t = t << 8 | o[i] & 255; cluster = (int) Math.clamp(t, 0, Integer.MAX_VALUE / 2); }
                case BLOC, BLOC_GROUPE -> bloc(a, b);
                default -> { }
            }
            q[0] = b;
        }
    }
    private void bloc(int a, int b) throws IOException {
        int[] q = {a}; longueur(q, b); int p = q[0]; if (p + 3 >= b) return; if ((o[p + 2] & 6) != 0) throw new IOException("paquets groupés");
        int t = Math.max(0, cluster + (short) ((o[p] & 255) << 8 | o[p + 1] & 255)); if (n > 0 && t < quand[n - 1]) t = quand[n - 1]; if (n >= PAQUETS_MAX) throw new IOException("trop de paquets");
        if (n == debut.length) { debut = Arrays.copyOf(debut, 2 * n); taille = Arrays.copyOf(taille, 2 * n); quand = Arrays.copyOf(quand, 2 * n); } debut[n] = p + 3; taille[n] = b - p - 3; quand[n++] = t;
    }
    private long id(int[] q, int fin) throws IOException { if (q[0] >= fin) throw new IOException("WebM coupé"); int k = Integer.numberOfLeadingZeros(o[q[0]] & 255) - 24; if (k > 3 || q[0] + k >= fin) throw new IOException("WebM abîmé"); long v = 0; for (int i = 0; i <= k; i++) v = v << 8 | o[q[0]++] & 255; return v; }
    /** Une longueur ; -1 quand le fichier ne la dit pas. */
    private long longueur(int[] q, int fin) throws IOException { if (q[0] >= fin) throw new IOException("WebM coupé"); int c = o[q[0]] & 255, k = Integer.numberOfLeadingZeros(c) - 24; if (k > 7 || q[0] + k >= fin) throw new IOException("WebM abîmé"); long v = c & (0x7F >> k); q[0]++; boolean pleine = v == 0x7F >> k; for (int i = 0; i < k; i++) { int x = o[q[0]++] & 255; pleine &= x == 255; v = v << 8 | x; } return pleine ? -1 : v; }
}
