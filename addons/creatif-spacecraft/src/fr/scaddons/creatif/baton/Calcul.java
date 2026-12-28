package fr.scaddons.creatif.baton;

import org.joml.Matrix3dc;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Calculs du bâton à vaisseaux, sans Minecraft : vitesse voulue pour rejoindre une pose, puis force et couple qui la donnent.
 * Vitesses en m/s et rad/s, repère monde.
 */
public final class Calcul {
    private Calcul() {}

    /** Vitesse maximale de n'importe quel point de la coque : sous les 12 m/s où un choc blesse les passagers. */
    public static final double V_MAX = 10.0;
    public static final double ACCELERATION = 20.0;
    public static final double V_DESCENTE = 3.0;
    /** Lancer : course, durée et marge gardée devant un obstacle. Il freine de lui-même avant la fin. */
    public static final double COURSE = 24.0, MARGE = 1.0;
    public static final int TICKS_LANCER = 60;
    static final double W_MAX = 1.2;
    static final double ALPHA_MAX = 4.0;
    /** Part de la vitesse gardée pour la rotation du point le plus éloigné. */
    private static final double V_BOUT = 7.0;
    private static final double GAIN = 4.0;

    /** Vitesse le long d'un écart : proportionnelle de près, freinage tenable avec {@code acceleration} de loin. */
    static double profil(double ecart, double max, double acceleration) {
        return Math.min(max, Math.min(GAIN * ecart, Math.sqrt(0.8 * acceleration * ecart)));
    }

    public static double alphaMax(double rayon) {
        return Math.min(ALPHA_MAX, ACCELERATION / Math.max(1.0, rayon));
    }

    /** Vitesse de rotation qui amène {@code actuelle} sur {@code voulue} par le plus court chemin. */
    public static Vector3d rotation(Quaterniondc actuelle, Quaterniondc voulue, double rayon, Vector3d dest) {
        double x = actuelle.x(), y = actuelle.y(), z = actuelle.z(), w = actuelle.w();
        Quaterniond d = new Quaterniond(voulue).mul(-x, -y, -z, w);
        double s = d.w < 0 ? -1 : 1;
        dest.set(d.x * s, d.y * s, d.z * s);
        double sin = dest.length();
        if (sin < 1.0e-9) return dest.zero();
        double angle = 2.0 * Math.atan2(sin, d.w * s);
        double max = Math.min(W_MAX, V_BOUT / Math.max(1.0, rayon));
        return dest.mul(profil(angle, max, alphaMax(rayon)) / sin);
    }

    /** Vitesse du point tenu vers sa cible ; {@code w} (rotation voulue) mange une part de la vitesse permise. */
    public static Vector3d translation(Vector3dc position, Vector3dc cible, double rayon, Vector3dc w, Vector3d dest) {
        dest.set(cible).sub(position);
        double ecart = dest.length();
        if (ecart < 1.0e-9) return dest.zero();
        return dest.mul(profil(ecart, V_MAX - w.length() * rayon, ACCELERATION) / ecart);
    }

    /** Complète {@code force} (déjà : gravité, propulseurs…) pour que l'accélération totale mène à {@code voulue}, bornée. */
    public static void force(Vector3dc vitesse, Vector3dc voulue, double masse, double dt, Vector3d force, Vector3d tmp) {
        borne(tmp.set(voulue).sub(vitesse).div(dt), ACCELERATION);
        force.set(tmp.mul(masse));
    }

    /** Même chose en rotation ; {@code inertie} = dans les axes du corps, {@code pose} = sa rotation. */
    public static void couple(Vector3dc rotation, Vector3dc voulue, Matrix3dc inertie, Quaterniondc pose, double alphaMax, double dt,
            Vector3d couple, Vector3d tmp) {
        borne(tmp.set(voulue).sub(rotation).div(dt), alphaMax);
        pose.transformInverse(tmp);
        inertie.transform(tmp);
        pose.transform(tmp);
        couple.set(tmp);
    }

    private static void borne(Vector3d v, double max) {
        double l = v.length();
        if (l > max) v.mul(max / l);
    }

    /** Même cap, sans tangage ni roulis. */
    public static Quaterniond aPlat(Quaterniondc q) {
        Vector3d avant = q.transform(new Vector3d(0, 0, 1));
        if (avant.x * avant.x + avant.z * avant.z < 1.0e-6) avant = q.transform(new Vector3d(0, -Math.signum(avant.y), 0));
        return new Quaterniond().rotationY(Math.atan2(avant.x, avant.z));
    }
}
