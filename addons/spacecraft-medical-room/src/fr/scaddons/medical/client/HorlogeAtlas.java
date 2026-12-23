package fr.scaddons.medical.client;

/** Ticks écoulés depuis le chargement de l'atlas des blocs : toutes ses images animées partent de là (TextureAtlasMixin). */
public final class HorlogeAtlas {
    private static int ticks;

    private HorlogeAtlas() {}

    public static void remettre() {
        ticks = 0;
    }

    public static void avancer() {
        ticks++;
    }

    static int ticks() {
        return ticks;
    }
}
