package fr.scaddons.horizon;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.BitSet;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import net.minecraft.network.VarInt;

/**
 * La coque visible d'un vaisseau : seulement les blocs qui touchent l'extérieur (l'intérieur n'est jamais envoyé),
 * avec leur état et leur peinture. Codée en séries puis compressée.
 */
public record Forme(int minX, int minY, int minZ, int tailleX, int tailleY, int tailleZ, int[] etats, int[] marques, int[] cases, short[] palette) {
    public static final int MAX_CASES = 400_000;
    private static final int MAX_BRUT = 8 << 20;
    private static final long MAX_VOLUME = 48L << 20;

    /** Photo des blocs, prise sur le fil du serveur ; le reste du travail se fait ailleurs. */
    public static final class Photo {
        final IntArrayList xyz = new IntArrayList();
        final IntArrayList etats = new IntArrayList();
        final IntArrayList marques = new IntArrayList();

        public void ajouter(int x, int y, int z, int etat, int marque) {
            xyz.add(x);
            xyz.add(y);
            xyz.add(z);
            etats.add(etat);
            marques.add(marque);
        }

        public int taille() {
            return etats.size();
        }
    }

    public static Forme de(Photo p) {
        int n = p.taille();
        if (n == 0) return null;
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (int i = 0; i < n; i++) {
            int x = p.xyz.getInt(i * 3), y = p.xyz.getInt(i * 3 + 1), z = p.xyz.getInt(i * 3 + 2);
            x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
            x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
        }
        int sx = x1 - x0 + 1, sy = y1 - y0 + 1, sz = z1 - z0 + 1;
        // grille élargie d'une case d'air tout autour : l'extérieur y est d'un seul tenant
        int gx = sx + 2, gy = sy + 2, gz = sz + 2;
        long volume = (long) gx * gy * gz;
        if (volume > MAX_VOLUME) return null;
        BitSet plein = new BitSet((int) volume);
        for (int i = 0; i < n; i++)
            plein.set(p.xyz.getInt(i * 3) - x0 + 1 + gx * (p.xyz.getInt(i * 3 + 2) - z0 + 1 + gz * (p.xyz.getInt(i * 3 + 1) - y0 + 1)));
        BitSet dehors = remplir(plein, gx, gy, gz);
        int couche = gx * gz;
        Long2IntOpenHashMap index = new Long2IntOpenHashMap();
        index.defaultReturnValue(-1);
        IntArrayList pe = new IntArrayList(), pm = new IntArrayList();
        long[] tri = new long[n];
        int gardes = 0;
        for (int i = 0; i < n; i++) {
            int x = p.xyz.getInt(i * 3) - x0, y = p.xyz.getInt(i * 3 + 1) - y0, z = p.xyz.getInt(i * 3 + 2) - z0;
            int g = x + 1 + gx * (z + 1 + gz * (y + 1));
            if (!(dehors.get(g - 1) || dehors.get(g + 1) || dehors.get(g - gx) || dehors.get(g + gx) || dehors.get(g - couche) || dehors.get(g + couche))) continue;
            long cle = (long) p.etats.getInt(i) << 32 | p.marques.getInt(i) & 0xFFFFFFFFL;
            int q = index.get(cle);
            if (q < 0) {
                q = pe.size();
                if (q > 32_000) q = 0;
                else {
                    index.put(cle, q);
                    pe.add(p.etats.getInt(i));
                    pm.add(p.marques.getInt(i));
                }
            }
            tri[gardes++] = (long) (x + sx * (z + sz * y)) << 16 | q;
        }
        if (gardes > MAX_CASES) return null;
        java.util.Arrays.sort(tri, 0, gardes);
        int[] cases = new int[gardes];
        short[] pal = new short[gardes];
        for (int i = 0; i < gardes; i++) {
            cases[i] = (int) (tri[i] >> 16);
            pal[i] = (short) tri[i];
        }
        // palette dans l'ordre des cases : la même coque donne toujours les mêmes octets
        int[] rang = new int[pe.size()], e = new int[rang.length], m = new int[rang.length];
        java.util.Arrays.fill(rang, -1);
        int vus = 0;
        for (int i = 0; i < gardes; i++) {
            int q = pal[i];
            if (rang[q] < 0) {
                e[vus] = pe.getInt(q);
                m[vus] = pm.getInt(q);
                rang[q] = vus++;
            }
            pal[i] = (short) rang[q];
        }
        return new Forme(x0, y0, z0, sx, sy, sz, java.util.Arrays.copyOf(e, vus), java.util.Arrays.copyOf(m, vus), cases, pal);
    }

    private static BitSet remplir(BitSet plein, int gx, int gy, int gz) {
        int volume = gx * gy * gz, couche = gx * gz;
        BitSet vu = new BitSet(volume);
        IntArrayList pile = new IntArrayList();
        vu.set(0);
        pile.push(0);
        while (!pile.isEmpty()) {
            int c = pile.popInt();
            int x = c % gx, z = c / gx % gz, y = c / couche;
            if (x > 0) voir(c - 1, plein, vu, pile);
            if (x < gx - 1) voir(c + 1, plein, vu, pile);
            if (z > 0) voir(c - gx, plein, vu, pile);
            if (z < gz - 1) voir(c + gx, plein, vu, pile);
            if (y > 0) voir(c - couche, plein, vu, pile);
            if (y < gy - 1) voir(c + couche, plein, vu, pile);
        }
        return vu;
    }

    private static void voir(int c, BitSet plein, BitSet vu, IntArrayList pile) {
        if (!vu.get(c) && !plein.get(c)) {
            vu.set(c);
            pile.push(c);
        }
    }

    public byte[] coder() {
        ByteBuf b = Unpooled.buffer();
        b.writeInt(minX).writeInt(minY).writeInt(minZ);
        VarInt.write(b, tailleX);
        VarInt.write(b, tailleY);
        VarInt.write(b, tailleZ);
        VarInt.write(b, etats.length);
        for (int i = 0; i < etats.length; i++) {
            VarInt.write(b, etats[i]);
            b.writeInt(marques[i]);
        }
        VarInt.write(b, cases.length);
        int fin = 0;
        for (int i = 0; i < cases.length; ) {
            int j = i + 1;
            while (j < cases.length && cases[j] == cases[j - 1] + 1 && palette[j] == palette[i]) j++;
            VarInt.write(b, cases[i] - fin);
            VarInt.write(b, palette[i]);
            VarInt.write(b, j - i);
            fin = cases[j - 1] + 1;
            i = j;
        }
        byte[] brut = new byte[b.readableBytes()];
        b.readBytes(brut);
        Deflater d = new Deflater(6);
        d.setInput(brut);
        d.finish();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(brut.length / 2 + 64);
        byte[] tampon = new byte[8192];
        while (!d.finished()) out.write(tampon, 0, d.deflate(tampon));
        d.end();
        return out.toByteArray();
    }

    /** Lecture prudente : tout ce qui sort des limites est refusé. */
    public static Forme lire(byte[] octets) {
        Inflater inf = new Inflater();
        inf.setInput(octets);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] tampon = new byte[8192];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(tampon);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) throw new IllegalArgumentException("forme coupée");
                out.write(tampon, 0, n);
                if (out.size() > MAX_BRUT) throw new IllegalArgumentException("forme trop grande");
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException(e);
        } finally {
            inf.end();
        }
        ByteBuf b = Unpooled.wrappedBuffer(out.toByteArray());
        int x = b.readInt(), y = b.readInt(), z = b.readInt();
        int sx = VarInt.read(b), sy = VarInt.read(b), sz = VarInt.read(b);
        if (sx < 1 || sy < 1 || sz < 1 || sx > 100_000 || sy > 100_000 || sz > 100_000 || (long) sx * sy * sz > MAX_VOLUME)
            throw new IllegalArgumentException("taille " + sx + "x" + sy + "x" + sz);
        int np = VarInt.read(b);
        if (np < 1 || np > 32_001) throw new IllegalArgumentException("palette " + np);
        int[] e = new int[np], m = new int[np];
        for (int i = 0; i < np; i++) {
            e[i] = VarInt.read(b);
            m[i] = b.readInt();
        }
        int n = VarInt.read(b);
        if (n < 0 || n > MAX_CASES) throw new IllegalArgumentException("cases " + n);
        int[] cases = new int[n];
        short[] pal = new short[n];
        int volume = sx * sy * sz;
        long fin = 0;
        for (int i = 0; i < n; ) {
            int saut = VarInt.read(b), q = VarInt.read(b), long1 = VarInt.read(b);
            if (saut < 0 || q < 0 || q >= np || long1 < 1 || long1 > n - i || fin + saut + long1 > volume) throw new IllegalArgumentException("série");
            fin += saut;
            for (int k = 0; k < long1; k++, i++) {
                cases[i] = (int) fin++;
                pal[i] = (short) q;
            }
        }
        return new Forme(x, y, z, sx, sy, sz, e, m, cases, pal);
    }
}
