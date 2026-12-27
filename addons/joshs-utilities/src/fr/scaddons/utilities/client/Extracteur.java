package fr.scaddons.utilities.client;

import fr.scaddons.utilities.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/**
 * Va chercher le son d'un morceau YouTube avec yt-dlp, un à la fois, et le garde le temps de la partie. Aucune classe du jeu ici.
 * Le programme reçoit une liste d'arguments fixe et un identifiant contrôlé, jamais un texte de joueur ; ni compte, ni cookie, ni configuration ou module du joueur ; il ne reçoit pas les variables de son ordinateur.
 */
final class Extracteur {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(Utilities.ID);
    static final int GARDES = 8, OCTETS = 150_000_000; static final long PLACE = 300_000_000L; private static final long DELAI = 120_000_000_000L;
    enum Etat { ATTEND, CHERCHE, PRET, REFUS, PANNE }
    static final class Travail { final String ref; volatile Etat etat = Etat.ATTEND; volatile String titre = ""; volatile int duree; volatile Path fichier; volatile List<String> liste = List.of(); volatile long fini; private volatile boolean presse; private int tours; private volatile long servi = System.nanoTime(); Travail(String r) { ref = r; } }
    /** Ce qui fait vraiment le travail ; les essais en mettent un autre. */
    interface Source { void chercher(Travail t, Path dossier) throws IOException, InterruptedException; }
    /** Refusé par YouTube : essayer autre chose ne sert à rien. */
    static final class Refus extends IOException { Refus(String m) { super(m); } }

    private static final Pattern REFUSEE = Pattern.compile("video (is )?unavailable|private video|sign in to confirm your age|not available in your country|members-only|join this channel|drm|copyright|has been removed|premieres in|live event|live stream|video is not available|playlist does not exist", Pattern.CASE_INSENSITIVE);
    private final Path la, sons; final Outils outils; private Source source = this::ytdlp; private final Map<String, Travail> travaux = new LinkedHashMap<>(); private Thread fil; private Travail encours; private volatile Process programme; private int sansMoteur; private boolean ferme;

    Extracteur(Path dossier, Outils.Machine m) { la = dossier; sons = la.resolve("sons"); outils = new Outils(la.resolve("outils"), m); vider(); Runtime.getRuntime().addShutdownHook(new Thread(this::fermer, "Jukebox, fin")); }
    void source(Source s) { source = s; }

    /** Le travail de ce morceau, commencé s'il ne l'était pas. presse : il doit se jouer maintenant, il passe devant celui qu'on préparait d'avance. */
    synchronized Travail demander(String ref, boolean presse) {
        if (!Youtube.valable(ref) || ferme) return null; Travail t = travaux.get(ref); long n = System.nanoTime(); if (t != null && (t.etat == Etat.PANNE || t.etat == Etat.REFUS) && n - t.fini > 60_000_000_000L) { travaux.remove(ref); t = null; } if (t != null && t.etat == Etat.PRET && t.fichier != null && !Files.exists(t.fichier)) { travaux.remove(ref); t = null; }
        if (t == null) travaux.put(ref, t = new Travail(ref)); t.servi = n; t.presse = presse; if (presse && t.etat == Etat.ATTEND && encours != null && !encours.presse) tuer(); if (t.etat == Etat.ATTEND && (fil == null || !fil.isAlive())) fil = Thread.ofPlatform().daemon().name("Jukebox, YouTube").start(this::tourner); return t;
    }
    /** Plus personne n'en a besoin : ce qui se cherche s'arrête, ce qui est prêt reste gardé. */
    synchronized void arreter() { travaux.values().removeIf(t -> t.etat == Etat.ATTEND || t.etat == Etat.CHERCHE); tuer(); }
    void fermer() { synchronized (this) { ferme = true; travaux.clear(); tuer(); if (fil != null) fil.interrupt(); } vider(); }
    private void tuer() { Process p = programme; if (p == null) return; p.descendants().forEach(ProcessHandle::destroyForcibly); p.destroyForcibly(); }
    private void vider() { for (String d : new String[]{"sons", "temp"}) { Path x = la.resolve(d); if (!Files.isDirectory(x, LinkOption.NOFOLLOW_LINKS)) continue; try (var l = Files.walk(x)) { l.sorted(Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (IOException e) { /* encore ouvert : la prochaine fois */ } }); } catch (IOException | UncheckedIOException e) { LOG.debug("Jukebox, ménage : {}", e.toString()); } } }

    private void tourner() {
        while (true) {
            Travail t; synchronized (this) { t = travaux.values().stream().filter(x -> x.etat == Etat.ATTEND).max(Comparator.comparing((Travail x) -> x.presse)).orElse(null); if (t == null || ferme) { fil = null; return; } encours = t; t.etat = Etat.CHERCHE; }
            Etat r; long debut = System.nanoTime();
            try { Files.createDirectories(sons); source.chercher(t, sons); r = Etat.PRET; }
            catch (Refus e) { LOG.info("Jukebox : YouTube refuse {} : {}", t.ref, e.getMessage()); r = Etat.REFUS; } catch (IOException | RuntimeException e) { LOG.warn("Jukebox : pas de son pour {} : {}", t.ref, e.toString()); r = Etat.PANNE; } catch (InterruptedException e) { r = Etat.PANNE; }
            synchronized (this) {
                encours = null; boolean voulu = travaux.get(t.ref) == t; if (!voulu) continue; Travail devant = travaux.values().stream().filter(x -> x.etat == Etat.ATTEND && x.presse).findFirst().orElse(null);
                if (r == Etat.PANNE && !t.presse && devant != null && t.tours++ < 3) { t.etat = Etat.ATTEND; continue; }      // coupé pour laisser passer un morceau pressé
                if (r == Etat.PRET) LOG.info("Jukebox : {} prêt en {} s", t.ref, (System.nanoTime() - debut) / 1_000_000_000L); t.fini = System.nanoTime(); t.etat = r; menage();
            }
        }
    }
    /** Huit morceaux et 300 Mo au plus : le plus ancien part. */
    private void menage() {
        List<Travail> l = new ArrayList<>(travaux.values().stream().filter(t -> t.fichier != null).sorted(Comparator.comparingLong(t -> t.servi)).toList()); long p = 0; for (Travail t : l) p += t.fichier.toFile().length();
        while (l.size() > GARDES || p > PLACE && l.size() > 1) { Travail t = l.removeFirst(); p -= t.fichier.toFile().length(); travaux.remove(t.ref); try { Files.deleteIfExists(t.fichier); } catch (IOException e) { /* lu en ce moment : effacé à la fin */ } } if (travaux.size() > 64) travaux.values().removeIf(t -> t.fichier == null && t.etat != Etat.ATTEND && t.etat != Etat.CHERCHE);
    }

    // --- yt-dlp
    private void ytdlp(Travail t, Path dossier) throws IOException, InterruptedException {
        outils.preparer(); IOException e; try { essayer(t, dossier); return; } catch (Refus r) { throw r; } catch (IOException x) { e = x; }
        if (voulu(t) && outils.rafraichir()) try { LOG.info("Jukebox : yt-dlp mis à jour, nouvel essai"); essayer(t, dossier); return; } catch (Refus r) { throw r; } catch (IOException x) { e = x; }
        if (String.valueOf(e.getMessage()).contains("Requested format is not available")) throw new Refus("direct ou sans son lisible"); throw e;
    }
    private boolean voulu(Travail t) { synchronized (this) { return !ferme && travaux.get(t.ref) == t && (t.presse || travaux.values().stream().noneMatch(x -> x.presse && x.etat == Etat.ATTEND)); } }
    /** Sans moteur JavaScript, trois secondes suffisent parfois ; sinon avec lui, une vingtaine. */
    private void essayer(Travail t, Path dossier) throws IOException, InterruptedException {
        if (sansMoteur < 3) try { lancer(t, dossier, false); sansMoteur = 0; return; } catch (IOException e) { sansMoteur++; if (e instanceof Refus || !voulu(t)) throw e; } lancer(t, dossier, true);
    }
    static List<String> commande(Path ytdlp, Path moteur, String ref, boolean avecMoteur, String fichier) {
        List<String> l = new ArrayList<>(List.of(ytdlp.toString(), "--ignore-config", "--no-plugin-dirs", "--no-remote-components", "--no-cookies", "--no-cookies-from-browser", "--no-cache-dir", "--no-progress", "--no-part", "--no-mtime", "--socket-timeout", "10", "--retries", "2", "--no-js-runtimes")); if (avecMoteur) l.addAll(List.of("--js-runtimes", "quickjs:" + moteur));
        String id = ref.substring(2); if (Youtube.liste(ref)) l.addAll(List.of("--flat-playlist", "--playlist-end", String.valueOf(Youtube.LISTE_MAX), "--print", "%(id)s", "--", "https://www.youtube.com/playlist?list=" + id));
        else l.addAll(List.of("--no-playlist", "--fixup", "never", "--match-filters", "!is_live & duration<=" + Youtube.DUREE_MAX, "--max-filesize", String.valueOf(OCTETS), "-f", "bestaudio[acodec=opus][ext=webm]", "--print", "after_move:%(duration)d %(title)s", "-o", fichier, "--", "https://www.youtube.com/watch?v=" + id)); return l;
    }
    private void lancer(Travail t, Path dossier, boolean avecMoteur) throws IOException, InterruptedException {
        Path temp = la.resolve("temp"); Files.createDirectories(temp); String nom = "son-" + t.ref.substring(2) + ".webm"; Path f = dossier.resolve(nom); Files.deleteIfExists(f);
        ProcessBuilder b = new ProcessBuilder(commande(outils.ytdlp().toAbsolutePath(), outils.moteur().toAbsolutePath(), t.ref, avecMoteur, nom)).directory(dossier.toFile()).redirectInput(ProcessBuilder.Redirect.PIPE); Map<String, String> v = b.environment(), garde = new HashMap<>(); for (String k : new String[]{"SystemRoot", "windir", "SystemDrive", "HTTPS_PROXY", "HTTP_PROXY", "NO_PROXY"}) if (v.get(k) != null) garde.put(k, v.get(k)); v.clear(); v.putAll(garde);
        String x = temp.toAbsolutePath().toString(); for (String k : new String[]{"TEMP", "TMP", "TMPDIR", "HOME", "USERPROFILE", "APPDATA", "XDG_CONFIG_HOME"}) v.put(k, x); v.put("PYTHONIOENCODING", "utf-8"); v.put("PYTHONUTF8", "1");
        Process p; synchronized (this) { if (ferme || travaux.get(t.ref) != t) throw new InterruptedException(); p = programme = b.start(); }
        try {
            p.getOutputStream().close(); Future<String> dit = lire(p.getInputStream()), plainte = lire(p.getErrorStream()); long fin = System.nanoTime() + DELAI; while (!p.waitFor(200, TimeUnit.MILLISECONDS)) if (System.nanoTime() > fin || Files.exists(f) && Files.size(f) > OCTETS) { tuer(); throw new IOException("trop long ou trop gros"); }
            String s, e; try { s = dit.get(5, TimeUnit.SECONDS); e = plainte.get(5, TimeUnit.SECONDS); } catch (ExecutionException | TimeoutException z) { throw new IOException("sortie illisible"); }
            if (Youtube.liste(t.ref)) { List<String> l = s.lines().map(String::strip).filter(i -> Youtube.valable("v:" + i)).distinct().limit(Youtube.LISTE_MAX).toList(); if (!l.isEmpty()) { t.liste = l; return; } }
            else if (p.exitValue() == 0 && Files.exists(f)) { String d = s.strip(); int k = d.indexOf(' '); int duree; try { duree = Integer.parseInt(k < 0 ? d : d.substring(0, k)); } catch (NumberFormatException z) { duree = 0; } t.duree = Math.clamp(duree, 0, Youtube.DUREE_MAX); t.titre = Mp3.propre(k < 0 ? "" : d.substring(k + 1)); t.fichier = f; return; }
            else if (p.exitValue() == 0) throw new Refus("direct, trop long ou sans son lisible");
            String r = e.lines().filter(i -> i.startsWith("ERROR")).reduce((a, c) -> c).orElse("code " + p.exitValue()); r = r.length() > 300 ? r.substring(0, 300) : r; if (REFUSEE.matcher(r).find()) throw new Refus(r); throw new IOException(r);
        } finally { tuer(); programme = null; if (t.fichier == null) try { Files.deleteIfExists(f); } catch (IOException z) { /* le ménage s'en chargera */ } }
    }
    private static Future<String> lire(InputStream e) {
        var r = new CompletableFuture<String>(); Thread.ofVirtual().start(() -> { var o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n; try (e) { while ((n = e.read(b)) > 0) if (o.size() < 65536) o.write(b, 0, n); } catch (IOException x) { /* programme arrêté */ } r.complete(o.toString(StandardCharsets.UTF_8)); }); return r;
    }
}
