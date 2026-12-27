package fr.scaddons.resizer.client;

/**
 * Le dessin d'un escalier, et rien d'autre. Les cotes (ligne des marches, hauteur, profondeur, forme de choc) viennent de {@code Motif}, la coupe par la case
 * et les raccords de {@code ModeleEscalier} : un nouveau style = une nouvelle classe et son image, sans toucher au reste.
 * Mesures en blocs ; le dessin ne descend pas à plus de {@code Motif.DESSOUS} sous la ligne des marches, ni à plus de
 * {@code ModeleEscalier.DEPASSE} au-dessus. Jamais de rambarde.
 */
interface StyleEscalier {
    /** Nom de l'image dans textures/block ; la version « _worn » sert à la pièce abîmée. */
    String image();

    /** Une marche. y : son dessus ; z0, z1 : son fond et son nez ; les bords libres (voir {@code libre}) portent un limon. */
    void marche(ModeleEscalier.Dessin t, double y, double z0, double z1);

    /** Ce qui court sous toutes les marches. */
    void dessous(ModeleEscalier.Dessin t);

    /** Le limon d'un bord libre. cote : 0 à gauche, 1 à droite ; pied : cette case est le bas de l'escalier. */
    void limon(ModeleEscalier.Dessin t, int cote, boolean pied);
}
