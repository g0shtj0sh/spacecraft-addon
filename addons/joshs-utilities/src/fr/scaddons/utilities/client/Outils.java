package fr.scaddons.utilities.client;

import java.io.*;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.*;
import java.util.function.IntConsumer;

/**
 * Les deux programmes libres qui trouvent le son d'une vidéo YouTube : yt-dlp et le moteur JavaScript QuickJS-ng. Aucune classe du jeu ici.
 * Pris une fois sur leurs publications officielles, dans le dossier du jeu ; rien n'est lancé sans que son empreinte SHA-256 soit bonne.
 * QuickJS-ng : version et empreinte écrites ici. yt-dlp change dès que YouTube change : ses empreintes viennent de sa liste officielle, dont la signature est vérifiée avec la clé publique de ses auteurs, écrite ici elle aussi.
 */
final class Outils {
    private static final String YTDLP = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/", QJS = "https://github.com/quickjs-ng/quickjs/releases/download/v0.19.0/"; private static final int MAX = 90_000_000;
    /** Clé de signature de yt-dlp, RSA 4096 bits, empreinte AC0CBBE6848D6A873464AF4E57CF65933B5A7581 (fichier public.key de son dépôt). */
    static final String CLE = "f4ac5f738c63c0b74b6196de42d5e6f371c0155fb35bd6ff9ea908e4f961197531135428375803399e002b947766fdf66acd480efa9018ac1eb418a7a0edf7d40dff92d1714a11975e44b61e01aaaa2a14a26d56a50e3bce04ecedbb75bad3b1cb113400a80ef04cfb88b765aa9a92fad0d21ccabdbb2f1aa681d37798dbd9da22cef9b3f49ca47f0be3e013d1f8cadcb00dad76cccc7a3e66429d538e3aee97644166754c71750f5f143a9df4b701298d8b0ce712628d6c698d185a26561edcd5a19bb590ece39d2e458eaff204724b2260c7ee93711e6eecfcf9dababa66405b4316bba4b7eda58439e9294986aff23fdc81ea1ff5fef673e84b8ba2a90e47a5b941f012bee167e96a2120ef92e7bee38f7d920f298c976bfd00ed0a2333080eac3f3ca334fe54290a92427e8a35d9ee01cd8e670169474a2bb7c320439823adcbc9ce905a41904e28057df4945d61c308ef5a5cd84fdde8ea15680632d094b2b6e4709916b9663bab9011cbfd391db48cdcae0353d7aab67c66895d5643c9d7b88f49809411be1e4f4e49f2e4bb71ab3726aaf58ef538c705baecd7804f10ef5f717c4a2ff08505bcd70d2bef02002b76aaa53289dc43fca271395f2faab327c10a162a96d7840c4dd027e92bae653a1d5c24e2227c284fb5a38ee14f28a76f7c7d463f86e7a9dcd39f32f10920c812d7f27cfb085fef4623b26493fcd98d";
    /** nom yt-dlp, nom QuickJS, empreinte de QuickJS, poids à annoncer en Mo. */
    record Machine(String ytdlp, String qjs, String empreinte, int mo) { }
    static Machine machine() { return machine(System.getProperty("os.name", ""), System.getProperty("os.arch", "")); }
    /** null : pas d'outil officiel pour cet ordinateur. */
    static Machine machine(String os, String puce) {
        os = os.toLowerCase(Locale.ROOT); boolean arm = puce.equals("aarch64") || puce.equals("arm64"), x64 = puce.equals("amd64") || puce.equals("x86_64"); if (!arm && !x64) return null;
        if (os.startsWith("windows")) return new Machine(arm ? "yt-dlp_arm64.exe" : "yt-dlp.exe", "qjs-windows-x86_64.exe", "b1315b129faab4fd7fa466946289f33446917476e86cbb5ad523124318e6628c", 26);
        if (os.startsWith("mac")) return arm ? new Machine("yt-dlp_macos", "qjs-darwin-arm64", "7d5cb645b74e3c3f69b5b3b1c0467851d8d6e597c6edff12f60492a5af09e662", 40) : new Machine("yt-dlp_macos", "qjs-darwin-x86_64", "e1238931b00aa6957cd47d87708d01004c316be42e35bc973e54b519f75ea0a1", 40);
        if (os.startsWith("linux")) return arm ? new Machine("yt-dlp_linux_aarch64", "qjs-linux-aarch64", "c2169b136a273bd2663285eced4f6a192ed2d1786bc29e3e24b723dbd4ddbf12", 44) : new Machine("yt-dlp_linux", "qjs-linux-x86_64", "a3ccc5e977de30b9441a9100fa07479f2e307330d9df6cd62dec0ea7e14393cb", 44); return null;
    }

    private final Path la; private final Machine m; private String attendu; private long regarde; volatile int pourcent = -1;
    Outils(Path dossier, Machine m) { la = dossier; this.m = m; }
    Path ytdlp() { return la.resolve(m.ytdlp); }
    Path moteur() { return la.resolve(m.qjs); }

    /** Tout est là et contrôlé, sinon va le chercher. Appelé avant chaque lancement : un fichier changé depuis est repris, jamais lancé. */
    void preparer() throws IOException, InterruptedException {
        if (m == null) throw new IOException("aucun outil pour cet ordinateur"); Files.createDirectories(la); if (attendu == null) attendu = liste(la.resolve("SHA2-256SUMS"), la.resolve("SHA2-256SUMS.sig")); if (attendu == null) chercherListe();
        try { if (!bon(moteur(), m.empreinte)) prendre(QJS + m.qjs, moteur(), m.empreinte, 0, 8); if (!bon(ytdlp(), attendu)) prendre(YTDLP + m.ytdlp, ytdlp(), attendu, 8, 100); }
        catch (Empreinte e) { attendu = null; chercherListe(); prendre(YTDLP + m.ytdlp, ytdlp(), attendu, 8, 100); }      // une version est sortie entre la liste et le fichier : une seule reprise
        finally { pourcent = -1; }
    }
    /** YouTube a changé ? Vrai si une version plus récente de yt-dlp vient d'être prise. Au plus une fois par heure. */
    boolean rafraichir() throws IOException, InterruptedException { long t = System.nanoTime(); if (regarde != 0 && t - regarde < 3_600_000_000_000L) return false; regarde = t | 1; String avant = attendu; chercherListe(); if (attendu.equals(avant)) return false; preparer(); return true; }
    private void chercherListe() throws IOException, InterruptedException {
        byte[] l = lire(YTDLP + "SHA2-256SUMS", 100_000, null), s = lire(YTDLP + "SHA2-256SUMS.sig", 10_000, null); String a = empreinte(l, s, m.ytdlp); if (a == null) throw new IOException("liste de yt-dlp mal signée : refusée");
        ecrire(la.resolve("SHA2-256SUMS"), l); ecrire(la.resolve("SHA2-256SUMS.sig"), s); attendu = a;
    }
    private String liste(Path l, Path s) { try { return Files.exists(l) && Files.exists(s) && Files.size(l) < 100_000 && Files.size(s) < 10_000 ? empreinte(Files.readAllBytes(l), Files.readAllBytes(s), m.ytdlp) : null; } catch (IOException e) { return null; } }
    /** L'empreinte de ce fichier dans la liste officielle, null si la signature est fausse ou s'il n'y est pas. */
    static String empreinte(byte[] liste, byte[] signature, String nom) {
        if (!signee(liste, signature, CLE)) return null; for (String x : new String(liste, StandardCharsets.US_ASCII).split("\n")) { String[] q = x.trim().split("\\s+"); if (q.length == 2 && q[1].equals(nom) && q[0].matches("[0-9a-f]{64}")) return q[0]; } return null;
    }
    /** Signature OpenPGP détachée, version 4, RSA et SHA-512 : la seule forme que yt-dlp publie. Toute autre est refusée. */
    static boolean signee(byte[] texte, byte[] s, String cle) {
        try {
            int p = 3, fin = 3 + ((s[1] & 255) << 8 | s[2] & 255); if ((s[0] & 255) != 0x89 || fin != s.length || s[p] != 4 || s[p + 1] != 0 || s[p + 2] != 1 || s[p + 3] != 10) return false; int h = (s[p + 4] & 255) << 8 | s[p + 5] & 255, signe = 6 + h, q = p + signe; q += 2 + ((s[q] & 255) << 8 | s[q + 1] & 255) + 2; int bits = (s[q] & 255) << 8 | s[q + 1] & 255, l = (bits + 7) / 8; q += 2; if (q + l != fin) return false;
            BigInteger n = new BigInteger(cle, 16); byte[] v = new byte[(n.bitLength() + 7) / 8]; System.arraycopy(s, q, v, v.length - l, l); Signature a = Signature.getInstance("SHA512withRSA"); a.initVerify(KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(n, BigInteger.valueOf(65537)))); a.update(texte); a.update(s, p, signe); a.update(new byte[]{4, (byte) 0xFF, (byte) (signe >>> 24), (byte) (signe >>> 16), (byte) (signe >>> 8), (byte) signe}); return a.verify(v);
        } catch (GeneralSecurityException | RuntimeException e) { return false; }
    }

    private static final class Empreinte extends IOException { Empreinte(String m) { super(m); } }
    static String sha(byte[] o) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(o)); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
    static boolean bon(Path f, String empreinte) throws IOException { return Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS) && Files.size(f) <= MAX && sha(Files.readAllBytes(f)).equals(empreinte); }
    private void prendre(String u, Path f, String empreinte, int de, int a) throws IOException, InterruptedException {
        pourcent = de; byte[] o = lire(u, MAX, x -> pourcent = de + (a - de) * x / 100); if (!sha(o).equals(empreinte)) throw new Empreinte(f.getFileName() + " : empreinte fausse, refusé"); ecrire(f, o); f.toFile().setExecutable(true, true);
    }
    private static void ecrire(Path f, byte[] o) throws IOException { Path t = f.resolveSibling(f.getFileName() + ".part"); Files.write(t, o); Files.move(t, f, StandardCopyOption.REPLACE_EXISTING); }
    /** GitHub seulement, en https, taille plafonnée. */
    static boolean officiel(URI u) { String h = u.getHost(); return "https".equals(u.getScheme()) && h != null && (h.equals("github.com") || h.endsWith(".githubusercontent.com")); }
    private static byte[] lire(String u, int max, IntConsumer suit) throws IOException, InterruptedException {
        try (HttpClient c = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(15)).build()) {
            URI a = URI.create(u); for (int i = 0; i < 5; i++) {
                if (!officiel(a)) throw new IOException("adresse refusée : " + a.getHost()); HttpResponse<InputStream> r = c.send(HttpRequest.newBuilder(a).timeout(Duration.ofSeconds(30)).header("User-Agent", "Minecraft-mod").build(), HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream e = r.body()) {
                    if (r.statusCode() / 100 == 3) { a = a.resolve(r.headers().firstValue("location").orElseThrow(() -> new IOException("redirection sans adresse"))); continue; } if (r.statusCode() != 200) throw new IOException("réponse " + r.statusCode()); long taille = r.headers().firstValueAsLong("content-length").orElse(0); if (taille > max) throw new IOException("fichier trop gros");
                    ByteArrayOutputStream o = new ByteArrayOutputStream((int) Math.max(8192, taille)); byte[] b = new byte[65536]; int n; while ((n = e.read(b)) > 0) { if (o.size() + n > max) throw new IOException("fichier trop gros"); if (Thread.interrupted()) throw new InterruptedException(); o.write(b, 0, n); if (suit != null && taille > 0) suit.accept((int) (100L * o.size() / taille)); } return o.toByteArray();
                }
            } throw new IOException("trop de redirections");
        }
    }
}
