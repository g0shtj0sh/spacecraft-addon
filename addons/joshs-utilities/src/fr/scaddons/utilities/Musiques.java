package fr.scaddons.utilities;

import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/** Les musiques du serveur : config/joshs_utilities/musiques/*.mp3 ; dans « libres/ », elles sont marquées libres (mode streamer). Et les radios des réglages. */
public final class Musiques {
    private Musiques() { }
    /** Une radio des réglages. */
    public static final class Radio { public String nom = "", adresse = ""; public boolean libre; }
    static final int MAX = 300; private static final java.util.concurrent.Semaphore PRISES = new java.util.concurrent.Semaphore(4); private static final long DUREE = 90_000_000_000L; private static volatile List<Morceau> liste = List.of(); private static final AtomicBoolean OCCUPE = new AtomicBoolean(); private static volatile long lue;
    static Path dossier() { return FabricLoader.getInstance().getConfigDir().resolve(Utilities.ID).resolve("musiques"); }
    public static List<Morceau> liste() { return liste; }
    static boolean libre(Morceau.Sorte s, String ref) { Morceau m = trouver(s, ref); return m != null && m.libre(); }
    /** Seulement ce que le serveur a lui-même trouvé dans son dossier ou ses réglages. */
    static Morceau trouver(Morceau.Sorte s, String ref) { for (Morceau m : liste) if (m.sorte() == s && m.ref().equals(ref)) return m; return null; }
    /** Le titre exact, ou le seul qui contient ces mots. */
    static Morceau chercher(String mots) {
        String q = mots.strip().toLowerCase(Locale.ROOT); Morceau un = null; if (q.length() < 2) return null; for (Morceau m : liste) { String t = m.titre().toLowerCase(Locale.ROOT); if (t.equals(q)) return m; } for (Morceau m : liste) if (m.titre().toLowerCase(Locale.ROOT).contains(q)) { if (un != null) return null; un = m; } return un;
    }
    /** Relit le dossier hors du fil du serveur, au plus toutes les dix secondes. */
    static void relire() { if (lue != 0 && System.nanoTime() - lue < 10_000_000_000L || !OCCUPE.compareAndSet(false, true)) return; Thread.ofVirtual().name("Jukebox, musiques").start(() -> { try { liste = lire(dossier(), Reglages.r.jukeboxRadios); } catch (IOException | RuntimeException e) { Sono.LOG.warn("Jukebox, dossier de musiques : {}", e.toString()); } finally { lue = System.nanoTime(); OCCUPE.set(false); } }); }
    /** Au démarrage, avant tout jukebox : une piste reprise doit être déjà connue. */
    static void premiere() { try { liste = lire(dossier(), Reglages.r.jukeboxRadios); } catch (IOException | RuntimeException e) { Sono.LOG.warn("Jukebox, dossier de musiques : {}", e.toString()); } lue = System.nanoTime(); }
    static List<Morceau> lire(Path d, List<Radio> radios) throws IOException {
        Files.createDirectories(d.resolve("libres")); List<Morceau> l = new ArrayList<>(); List<Path> f; try (Stream<Path> s = Files.walk(d, 3)) { f = s.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3")).sorted().limit(MAX).toList(); }
        for (Path p : f) try (PushbackInputStream e = new PushbackInputStream(Files.newInputStream(p), Mp3.LU)) {
            Mp3.Fiche x = Mp3.lire(e, Files.size(p)); if (x == null) { Sono.LOG.warn("Jukebox : {} n'est pas un MP3", p.getFileName()); continue; } String r = d.relativize(p).toString().replace('\\', '/'), n = p.getFileName().toString();
            l.add(new Morceau(Morceau.Sorte.SERVEUR, r, x.titre().isEmpty() ? Mp3.propre(n.substring(0, n.length() - 4).replace('_', ' ')) : x.titre(), "", r.startsWith("libres/"), x.duree()));
        } catch (IOException | RuntimeException e) { Sono.LOG.warn("Jukebox, {} : {}", p.getFileName(), e.toString()); }
        if (radios != null) for (Radio r : radios) if (r != null && r.nom != null && r.adresse != null && !Mp3.propre(r.nom).isEmpty()) l.add(new Morceau(Morceau.Sorte.RADIO, Mp3.propre(r.nom), Mp3.propre(r.nom), "", r.libre, 0)); return List.copyOf(l);
    }
    /** Ouvre une piste, contrôles refaits à chaque fois. Hors du fil du serveur. */
    static Adresses.Flux ouvrir(Morceau m, Adresses.Prise prise) throws IOException, InterruptedException {
        Reglages g = Reglages.r;
        switch (m.sorte()) {
            case SERVEUR -> { if (trouver(m.sorte(), m.ref()) == null) throw new Adresses.Refus("jukebox.refus.absente"); Path p = dossier().resolve(m.ref()); return new Adresses.Flux(new BufferedInputStream(Files.newInputStream(p), 32768), Files.size(p), "", false); }
            case RADIO -> { for (Radio r : g.jukeboxRadios) if (r != null && r.nom != null && Mp3.propre(r.nom).equals(m.ref())) { String h; try { h = new URI(r.adresse).getHost(); } catch (Exception e) { h = null; } if (h == null) throw new Adresses.Refus("jukebox.refus.adresse"); List<String> s = new ArrayList<>(g.jukeboxSites); s.add(h); return new Adresses.Flux(Adresses.ouvrir(Adresses.lire(r.adresse, s), s, prise).entree(), -1, "", true); } throw new Adresses.Refus("jukebox.refus.absente"); }
            default -> {
                // Un fichier : pris d'un coup, pour qu'une pause ne garde aucune connexion ouverte ; quatre à la fois pour tout le serveur, taille et durée limitées.
                if (!PRISES.tryAcquire(20, java.util.concurrent.TimeUnit.SECONDS)) throw new Adresses.Refus("jukebox.refus.reponse");
                try {
                    Adresses.Flux f = Adresses.ouvrir(Adresses.lire(m.ref(), g.jukeboxSites), g.jukeboxSites, prise); if (f.radio()) return f; int max = g.jukeboxMoMax * 1024 * 1024; if (f.taille() > max) { f.entree().close(); throw new Adresses.Refus("jukebox.refus.gros"); }
                    try (InputStream e = f.entree()) { byte[] b = prendre(e, max, System.nanoTime() + DUREE); return new Adresses.Flux(new ByteArrayInputStream(b), b.length, "", false); }
                } finally { PRISES.release(); }
            }
        }
    }
    static byte[] prendre(InputStream e, int max, long fin) throws IOException {
        ByteArrayOutputStream s = new ByteArrayOutputStream(1 << 20); byte[] b = new byte[16384]; for (int n; (n = e.read(b)) >= 0; ) { if (s.size() + n > max) throw new Adresses.Refus("jukebox.refus.gros"); if (System.nanoTime() - fin > 0) throw new Adresses.Refus("jukebox.refus.reponse"); s.write(b, 0, n); } return s.toByteArray();
    }
}
