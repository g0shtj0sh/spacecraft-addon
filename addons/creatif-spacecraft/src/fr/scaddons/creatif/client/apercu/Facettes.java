package fr.scaddons.creatif.client.apercu;

import java.util.Arrays;

/**
 * Facettes (quads) d'un plan, en tableaux : positions, texture, teinte, normale, sorte, bloc où elles sont et couleur moyenne à l'écran.
 * Aucune dépendance au jeu : l'allègement ({@link Allegement}) se teste hors jeu.
 */
public final class Facettes {
    public static final byte PLEINE = 0, DECOUPEE = 1, TRANSLUCIDE = 2;

    public float[] pos = new float[12 * 1024];
    public float[] uv = new float[8 * 1024];
    public float[] normale = new float[3 * 1024];
    public int[] teinte = new int[1024];
    /** Couleur moyenne 0xRRGGBB, teinte comprise : celle des formes simplifiées. */
    public int[] moyenne = new int[1024];
    public int[] bloc = new int[1024];
    public byte[] sorte = new byte[1024];
    public int n;

    public Facettes() {
    }

    /** Facettes d'un maillage déjà fait : les tableaux donnés sont lus, jamais modifiés ; sorte et couleur moyenne restent à remplir. */
    Facettes(float[] pos, float[] uv, float[] normale, int[] teinte) {
        this.pos = pos;
        this.uv = uv;
        this.normale = normale;
        this.teinte = teinte;
        n = teinte.length;
        moyenne = new int[n];
        bloc = new int[n];
        sorte = new byte[n];
    }

    /** Ajoute une facette (4 coins, 4 uv) et sa normale. */
    public void ajouter(float[] p, float[] t, int couleur, int moy, int numeroBloc, byte genre, float nx, float ny, float nz) {
        if (n == teinte.length) agrandir();
        System.arraycopy(p, 0, pos, n * 12, 12);
        System.arraycopy(t, 0, uv, n * 8, 8);
        teinte[n] = couleur;
        moyenne[n] = moy;
        bloc[n] = numeroBloc;
        sorte[n] = genre;
        normale[n * 3] = nx;
        normale[n * 3 + 1] = ny;
        normale[n * 3 + 2] = nz;
        n++;
    }

    /** Copie la facette {@code i} de {@code o}. */
    void copier(Facettes o, int i) {
        if (n == teinte.length) agrandir();
        System.arraycopy(o.pos, i * 12, pos, n * 12, 12);
        System.arraycopy(o.uv, i * 8, uv, n * 8, 8);
        System.arraycopy(o.normale, i * 3, normale, n * 3, 3);
        teinte[n] = o.teinte[i];
        moyenne[n] = o.moyenne[i];
        bloc[n] = o.bloc[i];
        sorte[n] = o.sorte[i];
        n++;
    }

    /** Aire de la facette, par ses deux diagonales : la moitié de leurs longueurs multipliées, fois le sinus de leur angle. */
    float aire(int i) {
        double premiere = 0, seconde = 0, produit = 0;
        for (int o = i * 12; o < i * 12 + 3; o++) {
            double d = pos[o + 6] - pos[o], e = pos[o + 9] - pos[o + 3];
            premiere += d * d;
            seconde += e * e;
            produit += d * e;
        }
        return (float) Math.sqrt(Math.max(0, premiere * seconde - produit * produit)) / 2;
    }

    private void agrandir() {
        int c = teinte.length + (teinte.length >> 1);
        pos = Arrays.copyOf(pos, c * 12);
        uv = Arrays.copyOf(uv, c * 8);
        normale = Arrays.copyOf(normale, c * 3);
        teinte = Arrays.copyOf(teinte, c);
        moyenne = Arrays.copyOf(moyenne, c);
        bloc = Arrays.copyOf(bloc, c);
        sorte = Arrays.copyOf(sorte, c);
    }
}
