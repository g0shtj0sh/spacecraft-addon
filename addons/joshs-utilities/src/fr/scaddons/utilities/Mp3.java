package fr.scaddons.utilities;

import java.io.*;
import java.nio.charset.*;

/** Titre et durée d'un MP3, lus dans ses premiers octets ; rien n'est décodé. */
public final class Mp3 {
    private Mp3() { }
    /** titre vide : inconnu ; duree 0 : inconnue   */
    public record Fiche(String titre, int duree) { }
    static final int TITRE = 80, LU = 256 * 1024;
    private static final int[] V1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0}, V2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0}, HZ = {44100, 48000, 32000, 0};

    /** Du texte venu d'ailleurs : ni couleur, ni retour à la ligne, ni caractère invisible, 80 signes au plus. */
    public static String propre(String s) {
        StringBuilder b = new StringBuilder(); s.codePoints().filter(c -> c != '§' && !Character.isISOControl(c) && Character.getType(c) != Character.FORMAT && Character.getType(c) != Character.PRIVATE_USE && Character.getType(c) != Character.SURROGATE).limit(TITRE).forEach(b::appendCodePoint); return b.toString().strip();
    }
    /** Longueur de l'étiquette ID3v2 au début, 0 sans étiquette. */
    static long etiquette(byte[] b, int n) { return n >= 14 && b[0] == 'I' && b[1] == 'D' && b[2] == '3' ? 10L + sept(b, 6) + ((b[5] & 16) != 0 ? 10 : 0) : 0; }
    private static int sept(byte[] b, int o) { return (b[o] & 127) << 21 | (b[o + 1] & 127) << 14 | (b[o + 2] & 127) << 7 | b[o + 3] & 127; }
    private static int huit(byte[] b, int o) { return (b[o] & 255) << 24 | (b[o + 1] & 255) << 16 | (b[o + 2] & 255) << 8 | b[o + 3] & 255; }

    /** e : au tout début du fichier, avec LU octets de retour ; laissé au premier octet du son. taille : celle du fichier. null si ce n'est pas un MP3. */
    public static Fiche lire(PushbackInputStream e, long taille) throws IOException {
        byte[] b = e.readNBytes(LU); long son = etiquette(b, b.length); String titre = son > 0 ? titre(b, (int) Math.min(son, b.length)) : ""; int o = (int) Math.min(son, b.length);
        if (son > b.length) { if (son > Math.max(taille, 0)) return null; e.skipNBytes(son - b.length); }
        if (son >= b.length) { b = e.readNBytes(LU); o = 0; } e.unread(b, o, b.length - o);
        for (int f = Math.min(b.length - 4, o + 8000); o < f; o++) { int d = duree(b, o, taille - son); if (d >= 0) return new Fiche(titre, d); } return null;
    }
    /** Durée si une trame commence en o, sinon -1 ; la trame suivante doit être là aussi, si on la voit. */
    private static int duree(byte[] b, int o, long octets) {
        int l = trame(b, o); if (l <= 0 || o + l + 4 <= b.length && trame(b, o + l) <= 0) return -1; int v = b[o + 1] >> 3 & 3, hz = HZ[b[o + 2] >> 2 & 3] >> (v == 3 ? 0 : v == 2 ? 1 : 2), par = v == 3 ? 1152 : 576; boolean mono = (b[o + 3] >> 6 & 3) == 3;
        int x = o + 4 + (v == 3 ? mono ? 17 : 32 : mono ? 9 : 17); if (x + 12 <= b.length) { int m = huit(b, x); if ((m == 0x58696E67 || m == 0x496E666F) && (huit(b, x + 4) & 1) != 0) return secondes((huit(b, x + 8) & 0xFFFFFFFFL) * par / hz); }
        if (o + 54 <= b.length && huit(b, o + 36) == 0x56425249) return secondes((huit(b, o + 50) & 0xFFFFFFFFL) * par / hz);
        return octets <= 0 ? 0 : secondes(octets * 8 / ((v == 3 ? V1 : V2)[b[o + 2] >> 4 & 15] * 1000L));
    }
    private static int secondes(long s) { return (int) Math.clamp(s, 0, 48 * 3600); }
    /** Longueur de la trame MPEG couche 3 qui commence en o, 0 sinon. */
    private static int trame(byte[] b, int o) {
        if (o + 4 > b.length || b[o] != -1 || (b[o + 1] & 0xE0) != 0xE0) return 0; int v = b[o + 1] >> 3 & 3, hz = HZ[b[o + 2] >> 2 & 3]; if (v == 1 || (b[o + 1] >> 1 & 3) != 1 || hz == 0) return 0; int k = (v == 3 ? V1 : V2)[b[o + 2] >> 4 & 15]; if (k == 0) return 0;
        return (v == 3 ? 144 : 72) * k * 1000 / (hz >> (v == 3 ? 0 : v == 2 ? 1 : 2)) + (b[o + 2] >> 1 & 1);
    }
    /** « Artiste - Titre » : le crédit des musiques CC BY reste visible. */
    private static String titre(byte[] b, int fin) {
        String t = "", a = ""; int v = b[3], o = 10; if (v < 3 || v > 4 || (b[5] & 0x80) != 0) return ""; if ((b[5] & 0x40) != 0) o += v == 4 ? sept(b, 10) : 4 + huit(b, 10);
        while (o >= 10 && o + 10 < fin && b[o] != 0) { String id = new String(b, o, 4, StandardCharsets.ISO_8859_1); int n = v == 4 ? sept(b, o + 4) : huit(b, o + 4); o += 10; if (n <= 0 || n > fin - o) break; if (id.equals("TIT2")) t = texte(b, o, n); else if (id.equals("TPE1")) a = texte(b, o, n); o += n; }
        return t.isEmpty() ? "" : propre(a.isEmpty() ? t : a + " - " + t);
    }
    private static String texte(byte[] b, int o, int n) {
        Charset c = switch (b[o]) { case 1 -> StandardCharsets.UTF_16; case 2 -> StandardCharsets.UTF_16BE; case 3 -> StandardCharsets.UTF_8; default -> StandardCharsets.ISO_8859_1; }; String s = new String(b, o + 1, n - 1, c); int z = s.indexOf(0); return propre(z >= 0 ? s.substring(0, z) : s);
    }
}
