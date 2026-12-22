package fr.scaddons.socle;

/**
 * Un canal = une plage de bits dans l'entier des marques, réservée à un addon.
 * Ajouter un canal ici pour un nouvel addon (ne jamais déplacer les existants : ils sont sauvegardés).
 */
public record Canal(String nom, int decalage, int bits) {
    /** SpaceCraft Painter : 0 = sans peinture, 1..16 = une des 16 couleurs (PaintColor.ordinal(), matériau standard),
     *  17..31 = couleur libre : la couleur est dans COULEUR_LIBRE, le matériau dans ce canal et MATIERE_HAUT (voir Peinture de Painter). */
    public static final Canal PEINTURE = new Canal("peinture", 0, 5);
    /** SpaceCraft Painter 0.7 : couleur 0xRRGGBB, lue seulement si PEINTURE vaut 17 ou plus. */
    public static final Canal COULEUR_LIBRE = new Canal("couleur_libre", 6, 24);
    /** SpaceCraft Painter 0.7 : bit haut du numéro de matériau. Il ne reste que le bit 31 pour un futur addon. */
    public static final Canal MATIERE_HAUT = new Canal("matiere_haut", 30, 1);
    /** SpaceCraft Créatif : 1 = bloc créatif (violet). */
    public static final Canal CREATIF = new Canal("creatif", 5, 1);

    private int max() {
        return (1 << bits) - 1;
    }

    public int lire(int marques) {
        return (marques >>> decalage) & max();
    }

    public int ecrire(int marques, int valeur) {
        return (marques & ~(max() << decalage)) | ((valeur & max()) << decalage);
    }
}
