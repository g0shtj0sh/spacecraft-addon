package fr.scaddons.horizon.client;

import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Mouvement reçu par à-coups, rendu lisse : on prolonge avec la vitesse et on résorbe l'écart en douceur. */
final class Suivi {
    /** Le vrai vaisseau est joué avec ce retard (en ticks) : l'image lointaine aussi, pour se superposer. */
    static final int RETARD = 3;
    double tick, x, y, z;
    final Quaternionf q = new Quaternionf();
    double vx, vy, vz;
    float wx, wy, wz;
    double ex, ey, ez;
    final Quaternionf eq = new Quaternionf();
    double limite = 40;

    void recevoir(double t, double nx, double ny, double nz, Quaternionf nq, double nvx, double nvy, double nvz, float nwx, float nwy, float nwz, double maintenant, boolean premier) {
        Vector3d avant = new Vector3d();
        Quaternionf qAvant = new Quaternionf();
        if (!premier) lire(maintenant, 0, avant, qAvant);
        limite = premier ? 40 : Math.clamp((t - tick) * 2, 10, 40);
        tick = t;
        x = nx;
        y = ny;
        z = nz;
        q.set(nq).normalize();
        vx = nvx;
        vy = nvy;
        vz = nvz;
        wx = nwx;
        wy = nwy;
        wz = nwz;
        ex = ey = ez = 0;
        eq.identity();
        if (!premier) caler(maintenant, avant, qAvant);
    }

    /** Le rendu part exactement de cette pose, puis rejoint la vraie trajectoire. */
    void caler(double maintenant, Vector3dc p, Quaternionf qp) {
        ex = ey = ez = 0;
        eq.identity();
        Vector3d cible = new Vector3d();
        Quaternionf qc = new Quaternionf();
        lire(maintenant, 0, cible, qc);
        if (cible.distanceSquared(p) > 200 * 200) return; // téléportation : pas de glissade
        ex = p.x() - cible.x;
        ey = p.y() - cible.y;
        ez = p.z() - cible.z;
        eq.set(qp).mul(qc.conjugate());
    }

    void tick() {
        ex *= 0.8;
        ey *= 0.8;
        ez *= 0.8;
        eq.nlerp(new Quaternionf(), 0.2F);
    }

    void lire(double maintenant, float partiel, Vector3d p, Quaternionf sortie) {
        double dt = Math.clamp(maintenant + partiel - RETARD - tick, -RETARD - 2, limite) * 0.05;
        double k = Math.pow(0.8, partiel);
        p.set(x + vx * dt + ex * k, y + vy * dt + ey * k, z + vz * dt + ez * k);
        float w = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
        sortie.identity();
        if (w > 1e-4F) sortie.rotateAxis((float) (w * dt), wx / w, wy / w, wz / w);
        sortie.mul(q);
        sortie.premul(new Quaternionf().nlerp(eq, (float) k));
    }
}
