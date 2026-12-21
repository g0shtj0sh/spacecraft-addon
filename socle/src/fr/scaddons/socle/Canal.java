package fr.scaddons.socle;

/**
 * Un canal = une plage de bits dans l'entier des marques, réservée à un addon.
 * Ajouter un canal ici pour un nouvel addon (ne jamais déplacer les existants : ils sont sauvegardés).
 */
public record Canal(String nom, int decalage, int bits) {
    /** SpaceCraft Painter : 0 = sans peinture, 1..16 = PaintColor.ordinal(). */
    public static final Canal PEINTURE = new Canal("peinture", 0, 5);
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
