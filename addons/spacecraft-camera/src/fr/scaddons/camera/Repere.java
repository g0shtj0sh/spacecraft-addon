package fr.scaddons.camera;

import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * L'orientation de la caméra : un repère (le monde, le pont d'un vaisseau, le corps en apesanteur), deux angles dedans,
 * et un reste qui s'efface en douceur quand on change de repère, pour que l'image ne saute jamais.
 */
final class Repere {
    private static final double FONDU = 7.0;

    private final Quaterniond base = new Quaterniond();
    private final Quaterniond reste = new Quaterniond();
    private final Quaterniond total = new Quaterniond();
    private final Quaterniond tmp = new Quaterniond();
    private final Vector3d v = new Vector3d();
    double lacet, tangage;

    /** Rotation « regarder » : lacet vers la droite, tangage vers le bas, en degrés. */
    static Quaterniond regard(double lacet, double tangage, Quaterniond dest) {
        return dest.rotationYXZ(-Math.toRadians(lacet), -Math.toRadians(tangage), 0.0);
    }

    void poser(Quaterniond nouvelleBase, double lacet, double tangage) {
        base.set(nouvelleBase);
        reste.identity();
        this.lacet = lacet;
        this.tangage = tangage;
    }

    void suivre(Quaterniond nouvelleBase) {
        base.set(nouvelleBase);
    }

    /** Change de repère sans bouger l'image. */
    void changer(Quaterniond nouvelleBase) {
        orientation(total);
        base.set(nouvelleBase);
        base.conjugate(tmp).mul(total);
        angles(tmp);
        regard(lacet, tangage, reste).conjugate().mul(tmp).normalize();
    }

    private void angles(Quaterniond q) {
        q.transform(v.set(0.0, 0.0, -1.0));
        double y = Math.clamp(v.y, -1.0, 1.0);
        tangage = -Math.toDegrees(Math.asin(y));
        if (Math.abs(y) > 0.9999) { // à la verticale, le haut de l'image donne le lacet
            q.transform(v.set(0.0, y > 0.0 ? -1.0 : 1.0, 0.0));
        }
        lacet = Math.toDegrees(Math.atan2(v.x, -v.z));
    }

    void souris(double droite, double bas) {
        lacet = Repere.angle(lacet + droite);
        tangage = Math.clamp(tangage + bas, -90.0, 90.0);
    }

    void avancer(double dt) {
        reste.slerp(tmp.identity(), 1.0 - Math.exp(-dt * FONDU));
    }

    Quaterniond orientation(Quaterniond dest) {
        return dest.set(base).mul(regard(lacet, tangage, tmp)).mul(reste).normalize();
    }

    /** Ramène un angle entre -180 et 180. */
    static double angle(double a) {
        return a - 360.0 * Math.rint(a / 360.0);
    }
}
