package fr.scaddons.utilities;

import de.maxhenkel.lame4j.Mp3Decoder;
import java.io.*;
import java.util.concurrent.*;

/** Une piste en train d'être lue : son fil ouvre, décode et prépare 3 s de son d'avance (48 kHz, un canal, tranches de 20 ms). */
final class Lecture implements AutoCloseable {
    static final int TRAME = 960, AVANCE = 150, REPRISE = 25;
    interface Source { Adresses.Flux ouvrir(Adresses.Prise prise) throws IOException, InterruptedException; }
    private final BlockingQueue<short[]> pretes = new ArrayBlockingQueue<>(AVANCE); private final Source source; private final int depart; private final Thread fil; private volatile Closeable flux; private volatile boolean ferme, lue; private boolean attend = true;
    /** Dit par le fil : ce qu'on sait de la piste, ou pourquoi elle ne se lit pas (clé de texte). */
    volatile Mp3.Fiche fiche; volatile String erreur; volatile boolean direct; private volatile long sorties;
    Lecture(Source s, int depart) { source = s; this.depart = Math.max(0, depart); fil = Thread.ofPlatform().daemon().name("Jukebox, lecture").start(this::lire); }

    /** La tranche suivante, ou null : rien de prêt. Après un manque, attend une demi-seconde d'avance pour ne pas hoqueter. */
    short[] trame() { if (attend && pretes.size() < REPRISE && !lue) return null; attend = false; short[] t = pretes.poll(); if (t == null) attend = true; else sorties++; return t; }
    boolean finie() { return lue && pretes.isEmpty(); }
    boolean commencee() { return sorties > 0; }
    int position() { return (direct ? 0 : depart) + (int) (sorties / 50); }

    private void lire() {
        Mp3Decoder d = null;
        try {
            Adresses.Flux f = source.ouvrir(this::tenir); tenir(f.entree()); direct = f.radio(); PushbackInputStream e = new PushbackInputStream(f.entree(), Mp3.LU);
            if (direct) fiche = new Mp3.Fiche(Mp3.propre(f.nom()), 0); else { Mp3.Fiche x = Mp3.lire(e, f.taille()); if (x == null) throw new Adresses.Refus("jukebox.refus.format"); fiche = x; }
            d = new Mp3Decoder(new Plein(e)); long passe = direct ? 0 : depart * 50L; Melange m = new Melange(); short[] s; int vides = 0;
            while (!ferme && (s = d.decodeNextFrame()) != null) {
                int c = d.getChannelCount(), hz = d.getSampleRate(); if (c < 1 || c > 2 || hz < 8000 || hz > 48000) { if (++vides > 200) throw new Adresses.Refus("jukebox.refus.format"); continue; }
                for (short[] t : m.passer(s, c, hz)) { if (passe > 0) { passe--; continue; } while (!ferme && !pretes.offer(t, 200, TimeUnit.MILLISECONDS)) { } }
            }
        } catch (Adresses.Refus r) { if (!ferme) erreur = r.cle; }
        catch (InterruptedException i) { ferme = true; }
        catch (Exception | LinkageError x) { if (!ferme) { erreur = sorties > 0 ? "jukebox.refus.coupure" : "jukebox.refus.format"; Sono.LOG.warn("Jukebox, lecture : {}", x.toString()); } }
        finally { lue = true; if (d != null) try { d.close(); } catch (IOException | RuntimeException x) { } fermerFlux(); }
    }
    /** Garde de quoi couper la connexion en cours, tout de suite si la piste est déjà fermée. */
    private void tenir(Closeable c) throws IOException { flux = c; if (ferme) { c.close(); throw new IOException("piste fermée"); } }
    private void fermerFlux() { Closeable f = flux; if (f != null) try { f.close(); } catch (IOException e) { } }
    @Override public void close() { ferme = true; fil.interrupt(); fermerFlux(); pretes.clear(); }

    /** Des lectures pleines : à flux tendu (une radio après une coupure), le réseau rend de petits bouts, et le décodeur se tait pour toujours s'il ne reçoit pas un paquet entier. */
    private static final class Plein extends FilterInputStream {
        Plein(InputStream e) { super(e); }
        @Override public int read(byte[] b, int o, int l) throws IOException { if (l == 0) return 0; int n = in.readNBytes(b, o, l); return n == 0 ? -1 : n; }
    }

    /** Met en un canal et à 48 kHz, puis coupe en tranches de 20 ms ; continu d'une trame MP3 à la suivante. */
    static final class Melange {
        private double pos; private float avant; private short[] t = new short[TRAME]; private int n;
        java.util.List<short[]> passer(short[] s, int canaux, int hz) {
            java.util.List<short[]> l = new java.util.ArrayList<>(3); double pas = hz / 48000.0; int m = s.length / canaux; float[] v = new float[m + 1]; v[0] = avant; for (int i = 0; i < m; i++) { float x = 0; for (int c = 0; c < canaux; c++) x += s[i * canaux + c]; v[i + 1] = x / canaux; }
            for (; pos < m; pos += pas) { int i = (int) pos; float k = (float) (pos - i); t[n++] = (short) Math.round(v[i] + (v[i + 1] - v[i]) * k); if (n == TRAME) { l.add(t); t = new short[TRAME]; n = 0; } } pos -= m; avant = v[m]; return l;
        }
    }
}
