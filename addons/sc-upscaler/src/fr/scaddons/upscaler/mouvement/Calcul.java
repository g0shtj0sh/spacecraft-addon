package fr.scaddons.upscaler.mouvement;

import org.joml.Matrix3d;
import org.joml.Matrix4f;
import org.joml.Vector3d;

/** Calculs du mouvement propre d'un objet, en double puis rendus en simple précision autour de la caméra. Sans Minecraft, sans rien créer. */
final class Calcul {
    /** Au-delà, l'objet s'est téléporté : 250 blocs/s, plus 4 blocs de marge. */
    static final double VITESSE_MAX = 250.0, MARGE = 4.0;
    private static final double IMMOBILE = 1.0e-4;
    private static final Matrix3d AVANT = new Matrix3d(), MAINTENANT = new Matrix3d();
    private static final Vector3d T = new Vector3d(), U = new Vector3d();

    private Calcul() {
    }

    /** Remplit versAvant et versLocal. */
    static void matrices(Objet o, Vector3d cameraAvant, Vector3d camera) {
        AVANT.set(o.aq);
        MAINTENANT.set(o.q).transpose();
        MAINTENANT.transform(T.set(camera.x - o.x, camera.y - o.y, camera.z - o.z)).add(o.cx, o.cy, o.cz);
        matrice(MAINTENANT, T, o.versLocal);

        // avant ∘ inverse(maintenant)
        AVANT.transform(T.set(o.cx - o.acx, o.cy - o.acy, o.cz - o.acz)).add(o.ax - cameraAvant.x, o.ay - cameraAvant.y, o.az - cameraAvant.z);
        AVANT.mul(MAINTENANT);
        T.sub(AVANT.transform(U.set(o.x - camera.x, o.y - camera.y, o.z - camera.z)));
        matrice(AVANT, T, o.versAvant);
    }

    /** Faux après une téléportation ou un demi-tour brusque : l'image d'avant ne dit alors rien de l'objet. */
    static boolean continu(Objet o, double secondes) {
        o.aq.transform(T.set(o.cx - o.acx, o.cy - o.acy, o.cz - o.acz)).add(o.ax, o.ay, o.az);
        return T.distance(o.x, o.y, o.z) <= saut(secondes) && Math.abs(o.q.dot(o.aq)) >= Math.sqrt(0.5) - 1.0e-9;
    }

    static double saut(double secondes) {
        return MARGE + VITESSE_MAX * Math.max(0.0, secondes);
    }

    /** Vrai si aucun point de la boîte n'a bougé : le mouvement de la caméra suffit. */
    static boolean immobile(Objet o) {
        if (o.x == o.ax && o.y == o.ay && o.z == o.az && o.cx == o.acx && o.cy == o.acy && o.cz == o.acz && o.q.equals(o.aq)) return true;
        for (int i = 0; i < 8; i++) {
            double x = o.boite[(i & 1) == 0 ? 0 : 3], y = o.boite[(i & 2) == 0 ? 1 : 4], z = o.boite[(i & 4) == 0 ? 2 : 5];
            o.aq.transform(T.set(x - o.acx, y - o.acy, z - o.acz)).add(o.ax, o.ay, o.az);
            o.q.transform(U.set(x - o.cx, y - o.cy, z - o.cz)).add(o.x, o.y, o.z);
            if (T.distance(U) > IMMOBILE) return false;
        }
        return true;
    }

    /** Distance de la caméra à la sphère qui entoure la boîte. */
    static double distance(Objet o, Vector3d camera) {
        double[] b = o.boite;
        double dx = b[3] - b[0], dy = b[4] - b[1], dz = b[5] - b[2];
        o.q.transform(T.set((b[0] + b[3]) / 2 - o.cx, (b[1] + b[4]) / 2 - o.cy, (b[2] + b[5]) / 2 - o.cz)).add(o.x, o.y, o.z);
        return Math.max(0.0, T.distance(camera) - Math.sqrt(dx * dx + dy * dy + dz * dz) / 2);
    }

    private static void matrice(Matrix3d m, Vector3d t, Matrix4f sortie) {
        sortie.set((float) m.m00, (float) m.m01, (float) m.m02, 0, (float) m.m10, (float) m.m11, (float) m.m12, 0,
            (float) m.m20, (float) m.m21, (float) m.m22, 0, (float) t.x, (float) t.y, (float) t.z, 1);
    }
}
