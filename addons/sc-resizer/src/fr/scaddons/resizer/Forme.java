package fr.scaddons.resizer;

/** Les trois formes réglables et leurs bornes. Seul endroit qui décide de ce qui est permis, côté client comme côté serveur. */
public enum Forme {
    PENTE(8, 8, 8), COIN(4, 4, 4), ESCALIER(8, 6, 4);

    /** Axes : 0 longueur, 1 hauteur, 2 largeur. */
    public final int[] max;

    Forme(int l, int h, int w) {
        max = new int[] {l, h, w};
    }

    public String cle() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Proportions permises, sans regarder les maximums par axe. */
    public boolean proportions(int l, int h, int w) {
        return switch (this) {
            case PENTE -> Math.min(l, h) <= 2 || Math.max(l, h) <= 4;
            case COIN -> {
                int[] t = {l, h, w};
                java.util.Arrays.sort(t);
                yield t[0] == 1 && (t[1] == 1 || t[1] == t[2]);
            }
            case ESCALIER -> l >= h;
        };
    }

    public boolean permise(int l, int h, int w) {
        return l >= 1 && h >= 1 && w >= 1 && l <= max[0] && h <= max[1] && w <= max[2] && proportions(l, h, w);
    }

    /** Taille permise suivante sur un axe, en sautant les proportions interdites (un coin passe de 1 à 3 de large) ; 0 s'il n'y en a pas. */
    public int suivante(int[] t, int axe, int sens) {
        int[] n = t.clone();
        for (n[axe] += sens; n[axe] >= 1 && n[axe] <= max[axe]; n[axe] += sens) if (proportions(n[0], n[1], n[2])) return n[axe];
        return 0;
    }

    /** Marches de 25 cm, jamais plus : un escalier n'est donc jamais plus haut que long. */
    public static int marches(int h) {
        return h * 4;
    }
}
