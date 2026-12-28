package fr.scaddons.upscaler.mouvement;

import java.util.Arrays;
import org.joml.Matrix4f;
import org.joml.Quaterniond;

/**
 * Un objet suivi d'une image à l'autre : sa pose, celle d'avant, sa boîte dans son repère. Réutilisé à chaque image, donc rien n'est créé en jeu.
 * Repère rigide : monde(p) = position + rotation·(p − centre).
 */
public final class Objet {
    /** Roues, tube de piston : boîtes qui suivent le vaisseau en dehors de ses cases. */
    static final int PARTIES_MAX = 32;

    public final long id;
    public final boolean vaisseau;
    /** Point relatif à la caméra vers point d'avant relatif à la caméra d'avant, et vers le repère de l'objet. Valables pour un objet rendu par Suivi. */
    public final Matrix4f versAvant = new Matrix4f(), versLocal = new Matrix4f();
    /** {minX, minY, minZ, maxX, maxY, maxZ} */
    public final double[] boite = new double[6];
    public double[] parties = new double[6];
    public int nombreParties;
    /** Cases pleines d'un vaisseau, null si elles manquent : la boîte compte alors tout entière. */
    public CartePleine carte;

    double x, y, z, cx, cy, cz, ax, ay, az, acx, acy, acz, distance;
    final Quaterniond q = new Quaterniond(), aq = new Quaterniond();
    long image = -1;
    boolean connu;

    Objet(long id, boolean vaisseau) {
        this.id = id;
        this.vaisseau = vaisseau;
    }

    /** La pose actuelle devient celle d'avant. */
    void avancer(long numero) {
        connu = image == numero - 1;
        image = numero;
        ax = x;
        ay = y;
        az = z;
        acx = cx;
        acy = cy;
        acz = cz;
        aq.set(q);
        nombreParties = 0;
        carte = null;
    }

    public Objet poser(double x, double y, double z, double qx, double qy, double qz, double qw, double cx, double cy, double cz) {
        this.x = x;
        this.y = y;
        this.z = z;
        q.set(qx, qy, qz, qw);
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        return this;
    }

    public Objet boite(double x0, double y0, double z0, double x1, double y1, double z1) {
        boite[0] = x0;
        boite[1] = y0;
        boite[2] = z0;
        boite[3] = x1;
        boite[4] = y1;
        boite[5] = z1;
        return this;
    }

    public void partie(double x0, double y0, double z0, double x1, double y1, double z1) {
        if (nombreParties == PARTIES_MAX || !(x0 < x1 && y0 < y1 && z0 < z1)) return;
        int i = nombreParties++ * 6;
        if (i == parties.length) parties = Arrays.copyOf(parties, i * 2);
        parties[i] = x0;
        parties[i + 1] = y0;
        parties[i + 2] = z0;
        parties[i + 3] = x1;
        parties[i + 4] = y1;
        parties[i + 5] = z1;
    }
}
