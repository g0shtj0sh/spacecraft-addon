package fr.scaddons.camera;

import org.joml.Quaterniond;

/** Ce que la caméra regarde, relu à chaque image. */
final class Sujet {
    enum Genre {
        /** À pied, à cheval, en vol : repère du monde. */
        MONDE,
        /** Debout dans un vaisseau : le repère est le vaisseau, même penché. */
        PONT,
        /** Apesanteur SpaceCraft : le repère est le corps, sans haut ni bas. */
        APESANTEUR,
        /** Assis dans un vaisseau : on tourne autour du vaisseau, le joueur n'est pas tourné. */
        VAISSEAU
    }

    Genre genre = Genre.MONDE;
    /** Regard du joueur dans son repère (degrés). */
    double lacet, tangage;
    /** Centre et rayon du vaisseau, pour {@link Genre#VAISSEAU}. */
    double x, y, z, rayon;

    /** Repère déduit de l'orientation en 1re personne : elle vaut repère × regard. */
    Quaterniond base(Quaterniond premierePersonne, Quaterniond dest) {
        if (genre == Genre.MONDE || genre == Genre.VAISSEAU) return dest.rotationY(Math.PI);
        if (genre == Genre.APESANTEUR) return dest.set(premierePersonne);
        return Repere.regard(lacet, tangage, dest).conjugate().premul(premierePersonne).normalize();
    }
}
