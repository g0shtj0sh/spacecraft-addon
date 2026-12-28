package fr.scaddons.upscaler.mouvement;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.joml.Vector3d;

/**
 * Garde la pose de chaque objet à l'image d'avant et en tire les mouvements à dessiner. Sans Minecraft.
 * Une image : {@link #commencer}, {@link #objet} pour chacun, {@link #finir}.
 */
public final class Suivi {
    public static final int VAISSEAUX_MAX = 64, ENTITES_MAX = 32;

    private final Long2ObjectOpenHashMap<Objet> objets = new Long2ObjectOpenHashMap<>();
    private final List<Objet> vus = new ArrayList<>(), vaisseaux = new ArrayList<>(), entites = new ArrayList<>(), sortie = new ArrayList<>();
    private final Vector3d cameraAvant = new Vector3d(), camera = new Vector3d();
    private Object monde;
    private long instant, image;
    private double secondes;
    private boolean vu, rupture;

    public void oublier() {
        objets.clear();
        vus.clear();
        vaisseaux.clear();
        entites.clear();
        sortie.clear();
        vu = false;
        monde = null;
    }

    /** Vrai si l'image d'avant ne peut pas servir : première image, autre monde, passage Terre / espace, téléportation de la caméra. */
    public boolean commencer(Object monde, double x, double y, double z, long nanos) {
        secondes = Math.clamp((nanos - instant) / 1.0e9, 0.0, 1.0);
        rupture = !vu || this.monde != monde || camera.distance(x, y, z) > Calcul.saut(secondes);
        cameraAvant.set(camera);
        camera.set(x, y, z);
        this.monde = monde;
        instant = nanos;
        vu = true;
        image++;
        vus.clear();
        return rupture;
    }

    /** L'objet de cette image, à poser aussitôt ; null s'il a déjà été donné. */
    public Objet objet(long id, boolean vaisseau) {
        Objet o = objets.get(id);
        if (o == null) objets.put(id, o = new Objet(id, vaisseau));
        else if (o.image == image) return null;
        o.avancer(image);
        vus.add(o);
        return o;
    }

    /**
     * Les vaisseaux d'abord, puis les entités, qui passent donc devant dans le dessin ; les plus proches d'abord.
     * @param details appelé pour les seuls vaisseaux qui bougent : cases pleines, roues
     */
    public List<Objet> finir(Consumer<Objet> details) {
        vaisseaux.clear();
        entites.clear();
        sortie.clear();
        if (!rupture) {
            for (int i = 0; i < vus.size(); i++) {
                Objet o = vus.get(i);
                if (!o.connu || !Calcul.continu(o, secondes) || Calcul.immobile(o)) continue;
                o.distance = Calcul.distance(o, camera);
                if (o.vaisseau) garder(vaisseaux, o, VAISSEAUX_MAX);
                else garder(entites, o, ENTITES_MAX);
            }
            for (int i = 0; i < vaisseaux.size(); i++) {
                Objet o = vaisseaux.get(i);
                if (details != null) details.accept(o);
                ajouter(o);
            }
            for (int i = 0; i < entites.size(); i++) ajouter(entites.get(i));
        }
        // Ce qui a disparu est oublié de temps en temps.
        if (objets.size() > 2 * vus.size() + 64) objets.values().removeIf(o -> o.image != image);
        return sortie;
    }

    private void ajouter(Objet o) {
        Calcul.matrices(o, cameraAvant, camera);
        sortie.add(o);
    }

    /** Range à sa place, du plus proche au plus loin, sans dépasser max. */
    private static void garder(List<Objet> liste, Objet o, int max) {
        int i = liste.size();
        if (i == max) {
            if (liste.get(i - 1).distance <= o.distance) return;
            liste.remove(--i);
        }
        while (i > 0 && liste.get(i - 1).distance > o.distance) i--;
        liste.add(i, o);
    }
}
