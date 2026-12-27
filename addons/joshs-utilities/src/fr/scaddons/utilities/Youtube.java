package fr.scaddons.utilities;

import java.net.*;
import java.util.*;
import java.util.regex.*;

/** Les liens YouTube et le suivi d'une vidéo, sans aucune classe du jeu. Le serveur ne contacte jamais YouTube : il ne garde qu'un identifiant et une position, le jeu de chaque joueur va chercher le son lui-même. */
public final class Youtube {
    private Youtube() { }
    public static final int JOUE = 1, FINI = 2, REFUS = 3, PREPARE = 4, PANNE = 5, LISTE_MAX = 20, DUREE_MAX = 2 * 3600;
    private static final Pattern VIDEO = Pattern.compile("[A-Za-z0-9_-]{11}"), LISTE = Pattern.compile("[A-Za-z0-9_-]{13,64}"), CHEMIN = Pattern.compile("/(?:shorts|live|embed|v)/([^/]+)/?");
    private static final Set<String> SITES = Set.of("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "www.youtube-nocookie.com");

    /** Ce lien mène-t-il à YouTube ? */
    public static boolean site(String s) { String h = hote(s); return h != null && (h.equals("youtu.be") || SITES.contains(h)); }
    public static String hote(String s) { try { String h = new URI(s.strip()).getHost(); return h == null ? null : h.toLowerCase(Locale.ROOT); } catch (URISyntaxException e) { return null; } }
    /** « v:identifiant » pour une vidéo, « l:identifiant » pour une playlist, null si le lien ne montre ni l'une ni l'autre. Une vidéo ouverte depuis une playlist reste une seule vidéo. */
    public static String lire(String s) {
        URI a; try { a = new URI(s.strip()); } catch (URISyntaxException e) { return null; } if (!"https".equalsIgnoreCase(a.getScheme()) || a.getRawUserInfo() != null || a.getPort() != -1 && a.getPort() != 443 || !site(s)) return null;
        String p = a.getRawPath() == null ? "" : a.getRawPath(), v = null; if (hote(s).equals("youtu.be")) v = p.isEmpty() ? null : p.substring(1); else { Matcher m = CHEMIN.matcher(p); if (p.equals("/watch")) v = champ(a, "v"); else if (m.matches() && !m.group(1).equals("videoseries")) v = m.group(1); }
        if (v != null) return VIDEO.matcher(v).matches() ? "v:" + v : null; String l = p.equals("/playlist") || p.equals("/watch") || p.equals("/embed/videoseries") ? champ(a, "list") : null; return l != null && LISTE.matcher(l).matches() ? "l:" + l : null;
    }
    private static String champ(URI a, String nom) { if (a.getRawQuery() != null) for (String q : a.getRawQuery().split("&")) if (q.startsWith(nom + "=")) return q.substring(nom.length() + 1); return null; }
    /** Une référence relue d'une sauvegarde, d'un plan ou d'un envoi. */
    public static boolean valable(String ref) { return ref != null && ref.length() > 2 && (ref.startsWith("v:") ? VIDEO : LISTE).matcher(ref.substring(2)).matches() && (ref.charAt(0) == 'v' || ref.charAt(0) == 'l') && ref.charAt(1) == ':'; }
    public static boolean liste(String ref) { return ref.startsWith("l:"); }
    /** Les vidéos d'une playlist, telles qu'un joueur les a lues : seulement de vrais identifiants, vingt au plus. */
    static List<String> propres(List<String> ids) { List<String> l = new ArrayList<>(); for (String i : ids) if (l.size() < LISTE_MAX && VIDEO.matcher(i).matches()) l.add("v:" + i); return l; }

    /** Une lecture : qui écoute, et où on en est. Le temps avance seulement si quelqu'un a vraiment le son. */
    static final class Suivi {
        private static final class Vu { int etat, duree; long quand; }
        /** ATTENTE : rien à faire ; SUIVANTE : passer à la suite ; REFUSEE : pareil, en le disant ; EN_PANNE : pareil, l'outil ne marche plus ; PERSONNE : aucun joueur présent ne peut la lire. */
        enum Suite { ATTENTE, SUIVANTE, REFUSEE, EN_PANNE, PERSONNE }
        /** OUBLI : un joueur qui ne dit plus rien ne compte plus. SANS_PERSONNE : une minute à attendre un lecteur, puis pause. ENSEMBLE : le premier prêt attend les autres huit secondes au plus, pour partir au même instant ; ceux qui finissent plus tard rejoignent en route. */
        static final int OUBLI = 100, SANS_PERSONNE = 1200, ENSEMBLE = 160; private static final int SAUT = 1000;
        final int essai; final String par; private final Map<UUID, Vu> vus = new HashMap<>(); private UUID maitre; private int seul, attente; private boolean parti, marche; private long avant; Suivi(int essai, String par) { this.essai = essai; this.par = par; }
        /** Le rapport d'un joueur présent ; faux s'il va trop vite. */
        boolean dire(UUID qui, String nom, int etat, int duree, long t) {
            if (etat < JOUE || etat > PANNE) return false; Vu v = vus.computeIfAbsent(qui, k -> new Vu()); if (v.quand != 0 && t >= v.quand && t - v.quand < 5) return false; v.quand = Math.max(1, t); v.etat = etat; if (duree > 0) v.duree = Math.min(duree, DUREE_MAX); if (nom.equals(par)) maitre = qui; return true;
        }
        boolean maitre(UUID qui) { return qui.equals(maitre); }
        /** La durée dite par celui qui a mis la vidéo, sinon la plus longue. */
        int duree() { Vu m = maitre == null ? null : vus.get(maitre); if (m != null && m.duree > 0) return m.duree; int d = 0; for (Vu v : vus.values()) d = Math.max(d, v.duree); return d; }
        /** Le son court-il chez les joueurs ? */
        boolean marche() { return marche; }
        Suite tic(Set<UUID> presents, int position, long t, int[] avance) { return tic(presents, position, t, t * 50_000_000L, avance); }
        /** Un tick, à cet instant (nanosecondes). avance[0] : les millisecondes de son écoulées, en vrai temps : un serveur qui rame ne ralentit pas la musique. */
        Suite tic(Set<UUID> presents, int position, long t, long instant, int[] avance) {
            int passe = avant == 0 ? 0 : (int) Math.clamp((instant - avant) / 1_000_000L, 0, SAUT); avant = passe > 0 || avant == 0 ? instant : avant; avance[0] = 0; marche = false;
            vus.entrySet().removeIf(e -> !presents.contains(e.getKey()) || t - e.getValue().quand > OUBLI || t < e.getValue().quand - 1); int joue = 0, fini = 0, refus = 0, prepare = 0, panne = 0; for (Vu v : vus.values()) switch (v.etat) { case JOUE -> joue++; case FINI -> fini++; case REFUS -> refus++; case PANNE -> { refus++; panne++; } default -> prepare++; }
            Vu m = maitre == null ? null : vus.get(maitre); int n = joue + fini + refus, d = duree(); if (n == 0) { if (presents.isEmpty() || prepare > 0) { seul = 0; return Suite.ATTENTE; } return ++seul > SANS_PERSONNE ? Suite.PERSONNE : Suite.ATTENTE; } seul = 0;
            // Un seul visiteur ne décide pas pour tous : il faut celui qui l'a mise, ou plus de la moitié de ceux qui écoutent. Chez les autres, elle peut encore se préparer.
            if (m != null && (m.etat == REFUS || m.etat == PANNE) && joue == 0 && prepare == 0 || refus * 2 > n + prepare) return panne * 2 > refus ? Suite.EN_PANNE : Suite.REFUSEE; if (m != null && m.etat == FINI || fini * 2 > n || d > 0 && position >= d + 2) return Suite.SUIVANTE;
            if (joue > 0 && (parti |= prepare == 0 || ++attente > ENSEMBLE)) { marche = true; avance[0] = passe; } return Suite.ATTENTE;
        }
    }
}
