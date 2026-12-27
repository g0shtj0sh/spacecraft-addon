package fr.scaddons.utilities;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import javax.net.ssl.*;

/**
 * Une adresse collée par un joueur : lue par le serveur seul, sites permis seulement, https sur le port 443, jamais une adresse privée.
 * L'adresse IP vérifiée est celle où l'on se connecte : un nom qui change de réponse entre les deux ne passe pas. Chaque redirection repasse par les mêmes contrôles.
 */
public final class Adresses {
    private Adresses() { }
    static final int LONGUEUR = 400, SAUTS = 3, ENTETES = 32 * 1024, ATTENTE_MS = 8000; private static final long REPONSE = 15_000_000_000L;
    /** Refus à montrer au joueur : une clé de texte. */
    public static final class Refus extends IOException { public final String cle; Refus(String cle) { super(cle); this.cle = cle; } }
    /** Ce qui arrive. taille -1 : inconnue ; radio : le site se dit radio, le son n'a pas de fin. */
    public record Flux(InputStream entree, long taille, String nom, boolean radio) { }
    /** Reçoit la prise dès qu'elle existe, pour pouvoir l'interrompre. */
    interface Prise { void tenir(Closeable c) throws IOException; }
    private static final Pattern JAM = Pattern.compile("https://(open\\.spotify\\.com/socialsession/[A-Za-z0-9]{8,64}|spotify\\.link/[A-Za-z0-9]{6,32})");

    /** Un lien de Jam, sans ce qui suit le « ? » ; null si ce n'en est pas un. Contrôlé par le serveur, et une seconde fois chez le joueur avant d'ouvrir. */
    public static String jam(String s) { String u = s.strip(); int k = u.indexOf('?'); if (k >= 0) u = u.substring(0, k); return JAM.matcher(u).matches() ? u : null; }

    /** Adresse propre et site permis, sans aucune connexion. */
    public static URI lire(String s, Collection<String> sites) throws Refus {
        String u = s.strip(); if (u.isEmpty() || u.length() > LONGUEUR) throw new Refus("jukebox.refus.adresse");
        URI a; try { a = new URI(u); } catch (URISyntaxException e) { throw new Refus("jukebox.refus.adresse"); }
        if (!"https".equalsIgnoreCase(a.getScheme())) throw new Refus("jukebox.refus.https");
        String h = a.getHost(); if (h == null || a.getRawUserInfo() != null || a.getPort() != -1 && a.getPort() != 443) throw new Refus("jukebox.refus.adresse"); h = h.toLowerCase(Locale.ROOT);
        if (h.equals("youtu.be") || h.equals("youtube.com") || h.endsWith(".youtube.com")) throw new Refus("jukebox.refus.youtube");
        if (h.equals("spotify.com") || h.endsWith(".spotify.com") || h.equals("spotify.link")) throw new Refus("jukebox.refus.spotify");
        if (!permis(h, sites)) throw new Refus(sites.stream().allMatch(String::isBlank) ? "jukebox.refus.aucun_site" : "jukebox.refus.site"); return a;
    }
    /** « exemple.org » permet ce nom seul ; « *.exemple.org » permet ses sous-domaines. */
    static boolean permis(String hote, Collection<String> sites) {
        for (String s : sites) { String x = s.strip().toLowerCase(Locale.ROOT); if (x.isEmpty()) continue; if (x.startsWith("*.") ? x.length() > 3 && hote.endsWith(x.substring(1)) : hote.equals(x)) return true; } return false;
    }
    /** Une adresse d'internet, ni locale, ni privée, ni réservée, ni cachée dans une adresse IPv6. */
    static boolean publique(InetAddress i) {
        if (i.isAnyLocalAddress() || i.isLoopbackAddress() || i.isLinkLocalAddress() || i.isSiteLocalAddress() || i.isMulticastAddress()) return false; byte[] b = i.getAddress(); int a = b[0] & 255, c = b[1] & 255;
        if (b.length == 4) return !(a == 0 || a == 10 || a == 127 || a >= 224 || a == 100 && c >= 64 && c < 128 || a == 169 && c == 254 || a == 172 && c >= 16 && c < 32 || a == 192 && c == 168 || a == 192 && c == 0 && (b[2] == 0 || b[2] == 2)
            || a == 192 && c == 88 && (b[2] & 255) == 99 || a == 198 && (c == 18 || c == 19) || a == 198 && c == 51 && b[2] == 100 || a == 203 && c == 0 && b[2] == 113);
        // IPv6 : seulement l'internet ordinaire (2000::/3), sans Teredo, 6to4 ni documentation, qui peuvent cacher une IPv4.
        return (a & 0xE0) == 0x20 && !(a == 0x20 && c == 0x02) && !(a == 0x20 && c == 0x01 && (b[2] == 0 && b[3] == 0 || (b[2] & 255) == 0x0D && (b[3] & 255) == 0xB8));
    }
    /** Ouvre l'adresse. Appelé hors du fil du serveur. */
    static Flux ouvrir(URI a, Collection<String> sites, Prise prise) throws IOException {
        for (int saut = 0; saut <= SAUTS; saut++) { Object r = demander(a, prise); if (r instanceof Flux f) return f; a = lire(a.resolve((String) r).toString(), sites); } throw new Refus("jukebox.refus.reponse");
    }
    private static Object demander(URI a, Prise prise) throws IOException {
        InetAddress[] ou; try { ou = InetAddress.getAllByName(a.getHost()); } catch (UnknownHostException e) { throw new Refus("jukebox.refus.reponse"); }
        for (InetAddress i : ou) if (!publique(i)) throw new Refus("jukebox.refus.privee");
        Socket nu = new Socket(); boolean garde = false;
        try {
            prise.tenir(nu); nu.connect(new InetSocketAddress(ou[0], 443), ATTENTE_MS); nu.setSoTimeout(ATTENTE_MS);
            SSLSocket s = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(nu, a.getHost(), 443, true); SSLParameters p = s.getSSLParameters(); p.setEndpointIdentificationAlgorithm("HTTPS"); s.setSSLParameters(p); s.startHandshake();
            String chemin = a.getRawPath() == null || a.getRawPath().isEmpty() ? "/" : a.getRawPath(); if (a.getRawQuery() != null) chemin += "?" + a.getRawQuery();
            s.getOutputStream().write(("GET " + chemin + " HTTP/1.1\r\nHost: " + a.getHost() + "\r\nUser-Agent: Mozilla/5.0 (compatible; jukebox)\r\nAccept: audio/mpeg, audio/*;q=0.5\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            Object r = repondre(s.getInputStream(), nu); garde = r instanceof Flux; return r;
        } catch (SSLException | SocketTimeoutException | SocketException | EOFException e) { throw new Refus("jukebox.refus.reponse"); }
        finally { if (!garde) nu.close(); }
    }
    /** Lit l'en-tête : rend un Flux, ou l'adresse d'une redirection. */
    static Object repondre(InputStream brut, Closeable prise) throws IOException {
        BufferedInputStream e = new BufferedInputStream(brut, 16384); long[] reste = {ENTETES, System.nanoTime() + REPONSE}; String[] tete = ligne(e, reste).split(" ", 3); int code; try { code = Integer.parseInt(tete[1]); } catch (RuntimeException x) { throw new Refus("jukebox.refus.reponse"); }
        Map<String, String> h = new HashMap<>(); for (String l; !(l = ligne(e, reste)).isEmpty(); ) { int k = l.indexOf(':'); if (k > 0) h.putIfAbsent(l.substring(0, k).strip().toLowerCase(Locale.ROOT), l.substring(k + 1).strip()); }
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) { String v = h.get("location"); if (v == null) throw new Refus("jukebox.refus.reponse"); return v; }
        if (code != 200) throw new Refus("jukebox.refus.reponse");
        String type = h.getOrDefault("content-type", "").toLowerCase(Locale.ROOT); if (!type.isEmpty() && !type.startsWith("audio/mpeg") && !type.startsWith("audio/mp3") && !type.startsWith("application/octet-stream")) throw new Refus("jukebox.refus.format");
        boolean morceaux = h.getOrDefault("transfer-encoding", "").toLowerCase(Locale.ROOT).contains("chunked"); long taille = -1; if (!morceaux && h.containsKey("content-length")) try { taille = Long.parseLong(h.get("content-length")); } catch (NumberFormatException x) { throw new Refus("jukebox.refus.reponse"); }
        InputStream s = morceaux ? new Decoupe(e) : e; return new Flux(new FilterInputStream(s) { @Override public int read(byte[] b, int o, int l) throws IOException { return in.read(b, o, l); } @Override public void close() throws IOException { prise.close(); } }, taille, h.getOrDefault("icy-name", ""), h.keySet().stream().anyMatch(k -> k.startsWith("icy-")));
    }
    /** reste : octets permis, puis heure limite. */
    private static String ligne(InputStream e, long[] reste) throws IOException {
        StringBuilder s = new StringBuilder(); for (int c; (c = e.read()) != '\n'; ) { if (c < 0 || --reste[0] < 0 || System.nanoTime() - reste[1] > 0) throw new Refus("jukebox.refus.reponse"); if (c != '\r') s.append((char) c); } return s.toString();
    }
    /** Corps envoyé par morceaux (« chunked »). */
    private static final class Decoupe extends InputStream {
        private final InputStream e; private long reste; private boolean premier = true, fini; Decoupe(InputStream e) { this.e = e; }
        private boolean suite() throws IOException {
            if (fini) return false; if (reste > 0) return true; long[] max = {1024, System.nanoTime() + REPONSE}; if (!premier) ligne(e, max); premier = false; String t = ligne(e, max); int k = t.indexOf(';'); if (k >= 0) t = t.substring(0, k);
            try { reste = Long.parseLong(t.strip(), 16); } catch (NumberFormatException x) { throw new IOException("morceau illisible"); } if (reste < 0) throw new IOException("morceau illisible"); if (reste == 0) fini = true; return !fini;
        }
        @Override public int read() throws IOException { if (!suite()) return -1; int c = e.read(); if (c >= 0) reste--; return c; }
        @Override public int read(byte[] b, int o, int l) throws IOException { if (l == 0) return 0; if (!suite()) return -1; int n = e.read(b, o, (int) Math.min(l, reste)); if (n > 0) reste -= n; return n; }
    }
}
