package fr.scaddons.utilities;

import com.google.gson.GsonBuilder;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;

/** Les réglages de CE joueur, gardés chez lui (config/joshs_utilities-musique.json) et appliqués au son qu'il reçoit ; rien ne change pour les autres. Aucune classe du jeu ici. */
public final class MaMusique {
    private MaMusique() { }
    public static final class Choix { public int volume = 70; public boolean streamer, baisse = true, youtube = true; /** Les outils pour YouTube se téléchargent : 0 pas encore demandé, 1 oui, 2 non. Rien ne part sur internet avant un oui. */ public int telecharger; public Set<Long> coupes = new HashSet<>(); }
    private static volatile Choix choix; private static volatile Set<Long> coupes = Set.of(); private static volatile long parole; private static final Map<Long, Float> GAINS = new java.util.concurrent.ConcurrentHashMap<>();
    /** Pour l'écran : la dernière force entendue de ce jukebox, 0 à 1, avant les réglages du joueur. */
    private static volatile long vu, vuQuand; private static volatile float force; public static final int SEUIL = 260;
    private static Path fichier() { return FabricLoader.getInstance().getConfigDir().resolve(Utilities.ID + "-musique.json"); }
    public static synchronized Choix choix() {
        if (choix == null) { Choix c = null; try { if (Files.exists(fichier())) c = new GsonBuilder().create().fromJson(Files.readString(fichier()), Choix.class); } catch (Exception e) { Sono.LOG.warn("Jukebox, réglages illisibles : {}", e.toString()); } if (c == null) c = new Choix(); if (c.coupes == null) c.coupes = new HashSet<>(); c.volume = Math.clamp(c.volume, 0, 100); coupes = Set.copyOf(c.coupes); choix = c; } return choix;
    }
    public static synchronized void garder() { Choix c = choix(); coupes = Set.copyOf(c.coupes); try { Files.writeString(fichier(), new GsonBuilder().setPrettyPrinting().create().toJson(c)); } catch (Exception e) { Sono.LOG.warn("Jukebox, réglages pas gardés : {}", e.toString()); } }
    public static float force(long jukebox) { return vu == jukebox && System.nanoTime() - vuQuand < 300_000_000L ? force : 0; }

    /** Le volume de ce joueur pour un morceau YouTube, 0 à 1 : son curseur, moins quand quelqu'un parle, rien s'il l'a coupé. */
    public static float video(long jukebox) { return voir(jukebox) ? volume() : 0; }
    /** Pour les barres de l'écran : ce que ce jukebox vient de jouer. */
    public static void niveau(long jukebox, short[] s) { force = (float) Math.min(1, moyenne(s) / 9000); vu = jukebox; vuQuand = System.nanoTime(); }
    private static float volume() { Choix c = choix(); long p = parole; return c.volume * c.volume / 10000F * (c.baisse && p != 0 && System.nanoTime() - p < 700_000_000L ? .3F : 1); }
    /** Les jukebox entendus ces deux dernières secondes, même coupés : ceux que la touche coupe ou remet. */
    private static final Map<Long, Long> ENTENDUS = new java.util.concurrent.ConcurrentHashMap<>();
    public static void entendre(long jukebox) { ENTENDUS.put(jukebox, System.nanoTime()); }
    /** Coupe pour ce joueur tout ce qu'il entend ; si tout l'est déjà, remet tout. Rend 1 coupé, 0 remis, -1 aucun jukebox ici. */
    public static int basculer() { long t = System.nanoTime(); ENTENDUS.values().removeIf(q -> t - q > 2_000_000_000L); Set<Long> ici = Set.copyOf(ENTENDUS.keySet()); if (ici.isEmpty()) return -1; Choix c = choix(); boolean remet = c.coupes.containsAll(ici); if (remet) c.coupes.removeAll(ici); else c.coupes.addAll(ici); garder(); return remet ? 0 : 1; }
    /** La question du lecteur se pose-t-elle à ce joueur pour ce jukebox ? */
    public static boolean demander(long jukebox) { return choix().telecharger == 0 && suit(jukebox); }
    public static void repondre(boolean oui) { choix().telecharger = oui ? 1 : 2; garder(); }
    /** Un morceau YouTube n'est jamais « libre » : le mode streamer la ferme, comme un jukebox coupé. */
    public static boolean voir(long jukebox) { return choix().telecharger == 1 && suit(jukebox); }
    private static boolean suit(long jukebox) { Choix c = choix(); return c.youtube && !c.streamer && !c.coupes.contains(jukebox); }
    /** Quelqu'un parle : seulement au-dessus du souffle d'un micro ouvert. */
    public static void parole(short[] s) { if (moyenne(s) > SEUIL) parole = System.nanoTime() | 1; }
    private static double moyenne(short[] s) { double e = 0; for (short v : s) e += v * (double) v; return Math.sqrt(e / s.length); }
    /** numero : jukebox et « libre » (Diffuseur.canal). Rend le son à jouer ; le volume glisse, sans claquement. */
    public static short[] passer(long numero, short[] s) {
        long j = numero >>> 1; Choix c = choix(); entendre(j); vu = j; force = (float) Math.min(1, moyenne(s) / 9000); vuQuand = System.nanoTime(); boolean coupe = coupes.contains(j) || c.streamer && (numero & 1) == 0; long p = parole;
        float but = coupe ? 0 : c.volume * c.volume / 10000F * (c.baisse && p != 0 && System.nanoTime() - p < 700_000_000L ? .3F : 1), g = coupe ? 0 : GAINS.getOrDefault(numero, but), pas = 1F / (48000 * .25F); short[] r = new short[s.length];
        for (int i = 0; i < s.length; i++) { g = g < but ? Math.min(but, g + pas) : Math.max(but, g - pas); r[i] = (short) (s[i] * g); } if (GAINS.size() > 64) GAINS.clear(); GAINS.put(numero, g); return r;
    }
}
