package fr.scaddons.resizer.client;

/** Premier style : marches et limon en acier, filet ambre. */
final class StyleBord implements StyleEscalier {
    private static final double U = 1 / 16.0;
    /** Les marches entrent un peu dans le limon : aucun jour entre les deux. */
    private static final double BORD = 2.8 * U;
    /** Places dans l'image, dessinée par outils/texture_escalier.py. */
    private static final double[] COQUE = zone(0, 0, 32, 11), SEMELLE = zone(0, 11, 32, 17), NEZ = zone(0, 17, 32, 20), GRAPHITE = zone(32, 0, 64, 16),
        OR = zone(32, 16, 40, 20), LUMIERE = zone(40, 16, 48, 20), SABOT = zone(48, 16, 64, 24), GIRON = zone(0, 32, 32, 64);

    private static double[] zone(double u0, double v0, double u1, double v1) {
        return ModeleEscalier.zone(u0, v0, u1, v1);
    }

    @Override
    public String image() {
        return "deck_stairs";
    }

    @Override
    public void marche(ModeleEscalier.Dessin t, double y, double z0, double z1) {
        double x0 = t.libre(0) ? BORD : 0, x1 = t.libre(1) ? 1 - BORD : 1;
        t.pave(x0, x1, y - 6.3 * U, y - .7 * U, z0 - .7 * U, z1 - .7 * U, GRAPHITE, false);
        t.pave(x0, x1, y - .7 * U, y, z0, z1 - 1.1 * U, GIRON, false);
        t.pave(x0, x1, y - U, y, z1 - 1.1 * U, z1, NEZ, false);
        t.pave(x0 + 2 * U, x1 - 2 * U, y - 1.7 * U, y - U, z1 - .7 * U, z1 - .45 * U, LUMIERE, true);
    }

    @Override
    public void dessous(ModeleEscalier.Dessin t) {
        t.bande(t.libre(0) ? BORD : 0, t.libre(1) ? 1 - BORD : 1, -7.15 * U, -5.6 * U, GRAPHITE);
    }

    @Override
    public void limon(ModeleEscalier.Dessin t, int cote, boolean pied) {
        bande(t, cote, .08, 3.12, -1, 1.76, SEMELLE);
        bande(t, cote, .15, 3.05, -1.7, -1, OR);
        bande(t, cote, .3, 2.9, -7.2, -1.7, COQUE);
        // Un cheveu plus large que le limon, en retrait devant et dessous : jamais deux faces dans le même plan.
        if (pied) t.pave(x(cote, .04, 3.16), x(cote, 3.16, .04), .003, 2.5 * U, 1 - 2.6 * U, .997, SABOT, false);
    }

    private static void bande(ModeleEscalier.Dessin t, int cote, double a, double b, double bas, double haut, double[] zone) {
        t.bande(x(cote, a, b), x(cote, b, a), bas * U, haut * U, zone);
    }

    /** Mesure prise depuis le bord libre : a à gauche, b vue de l'autre côté. */
    private static double x(int cote, double a, double b) {
        return cote == 0 ? a * U : 1 - b * U;
    }
}
