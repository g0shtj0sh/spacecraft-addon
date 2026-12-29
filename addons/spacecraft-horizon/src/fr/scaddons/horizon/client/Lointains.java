package fr.scaddons.horizon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.space.ghost.ClientGhosts;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.space.slice.SpaceSliceLevels;
import com.spacecraft.space.slice.SpaceSlices;
import fr.scaddons.horizon.Forme;
import fr.scaddons.horizon.Horizon;
import fr.scaddons.horizon.reseau.Paquets;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/**
 * Client : ce que le serveur dit exister au loin, et son dessin.
 * Un objet à 3 000 blocs est dessiné juste avant la limite de vue, réduit d'autant : même image à l'écran, mais dans le plan
 * de coupe et sans brume totale, avec les mêmes shaders que le reste.
 */
public final class Lointains {
    private static final Int2ObjectLinkedOpenHashMap<Navire> NAVIRES = new Int2ObjectLinkedOpenHashMap<>();
    private static final Object2LongOpenHashMap<UUID> VRAIS = new Object2LongOpenHashMap<>();
    private static final Identifier BLANC = Identifier.fromNamespaceAndPath(Horizon.ID, "block/blanc");
    private static final int FACES_MAX = 60_000;
    /** L'image lointaine reste en place ce temps-là quand le vrai vaisseau n'est plus dessiné (image suivante). */
    private static long image;
    private static long ticks;
    private static double decalage = Double.NaN;
    private static Set<UUID> fantomes = Set.of();
    private static List<Dessin> dessins = List.of();
    private static Object modeles;
    // mesures
    static int facesDernieres, naviresDerniers, cachesDerniers;
    static long nanosExtraction, nanosEmission, images;

    private Lointains() {}

    private static final class Navire {
        final int numero;
        final UUID id;
        Forme forme;
        Maillage maillage;
        CompletableFuture<Maillage> enCours;
        final Suivi suivi = new Suivi();
        boolean place;
        float cx, cy, cz;
        volatile boolean cache;
        long verifie;
        boolean vraiAvant;

        Navire(int numero, UUID id) {
            this.numero = numero;
            this.id = id;
        }

        void mailler() {
            Forme f = forme;
            if (f != null) enCours = CompletableFuture.supplyAsync(() -> new Maillage(f), Util.backgroundExecutor());
        }
    }

    private record Dessin(Maillage.Niveau niveau, Matrix3f rotation, float x, float y, float z, float echelle, float[] cam, float[] ombres,
                          float bx, float by, float bz, float demiX, float demiY, float demiZ, Quaternionf q) {}

    // ---- réception ----

    static void vider() {
        NAVIRES.clear();
        dessins = List.of();
        decalage = Double.NaN;
    }

    static void forme(Paquets.FormeVaisseau p) {
        try {
            Forme f = Forme.lire(p.octets());
            Navire n = NAVIRES.get(p.numero());
            if (n == null || !n.id.equals(p.vaisseau())) NAVIRES.put(p.numero(), n = new Navire(p.numero(), p.vaisseau()));
            n.forme = f;
            n.mailler();
        } catch (RuntimeException e) {
            Horizon.LOG.warn("Forme refusée : {}", e.toString());
        }
    }

    static void mouvements(Paquets.Mouvements p) {
        double d = p.tick() - ticks;
        if (Double.isNaN(decalage) || Math.abs(d - decalage) > 20) decalage = d;
        else decalage += (d - decalage) * 0.1;
        double maintenant = ticks + decalage;
        for (Paquets.Pose q : p.vaisseaux()) {
            Navire n = NAVIRES.get(q.numero());
            if (n == null) continue;
            n.suivi.recevoir(p.tick(), q.x(), q.y(), q.z(), new Quaternionf(q.qx(), q.qy(), q.qz(), q.qw()), q.vx(), q.vy(), q.vz(), q.wx(), q.wy(), q.wz(), maintenant, !n.place);
            n.cx = q.cx();
            n.cy = q.cy();
            n.cz = q.cz();
            n.place = true;
        }
    }

    static void retrait(Paquets.Retrait p) {
        if (p.tout()) vider();
        for (int n : p.vaisseaux()) NAVIRES.remove(n);
    }

    public static void vraiDessine(UUID id) {
        VRAIS.put(id, image);
    }

    static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) {
            if (!NAVIRES.isEmpty()) vider();
            return;
        }
        // textures ou modèles rechargés : couleurs à refaire
        Object m = mc.getModelManager().getBlockStateModelSet();
        if (m != modeles) {
            modeles = m;
            NAVIRES.values().forEach(Navire::mailler);
        }
        for (Navire n : NAVIRES.values()) {
            n.suivi.tick();
            if (n.enCours != null && n.enCours.isDone()) {
                try {
                    n.maillage = n.enCours.join();
                } catch (RuntimeException e) {
                    Horizon.LOG.warn("Maillage impossible : {}", e.toString());
                }
                n.enCours = null;
            }
        }
        if (SpaceSliceLevels.indexOf(level).isPresent()) {
            Set<UUID> f = new HashSet<>();
            for (ClientGhosts.ShipView v : ClientGhosts.shipViews()) f.add(v.id());
            fantomes = f;
        } else fantomes = Set.of();
        if (VRAIS.size() > 256) VRAIS.object2LongEntrySet().removeIf(e -> image - e.getLongValue() > 100);
    }

    // ---- image ----

    static void extraire(LevelExtractionContext ctx) {
        long debut = System.nanoTime();
        image++;
        Rapproche.image();
        ClientLevel level = ctx.level();
        ReglagesClient r = ReglagesClient.get();
        Minecraft mc = Minecraft.getInstance();
        if (level == null || NAVIRES.isEmpty()) {
            dessins = List.of();
            return;
        }
        float partiel = ctx.deltaTracker().getGameTimeDeltaPartialTick(level.tickRateManager().runsNormally());
        Vec3 cam = ctx.camera().position();
        Frustum champ = ctx.camera().getCullFrustum();
        OptionalInt tranche = SpaceSliceLevels.indexOf(level);
        double maintenant = ticks + decalage;
        int vue = mc.options.getEffectiveRenderDistance() * 16;
        // DH fond la fin de la vue de Minecraft dans ses paysages : rester avant ce fondu
        double limite = vue * (Relief.PRESENT ? 0.6 : 0.86);
        double focale = mc.getWindow().getHeight() / 2.0 / Math.tan(Math.toRadians(ctx.camera().getFov()) / 2);
        double seuil = r.qualite == 0 ? 3 : r.qualite == 1 ? 1.6 : 0.8;
        Map<UUID, ShipEntity> vrais = new HashMap<>();
        for (ShipEntity s : ShipManager.get(level).ships()) vrais.put(s.getUUID(), s);
        List<Dessin> liste = new ArrayList<>();
        Vector3d p = new Vector3d(), com = new Vector3d();
        int faces = 0, caches = 0;
        for (Navire n : NAVIRES.values()) {
            if (!n.place || n.maillage == null || r.distanceVaisseaux == 0) continue;
            boolean vrai = VRAIS.getOrDefault(n.id, -10L) >= image - 1 || fantomes.contains(n.id);
            ShipEntity entite = vrais.get(n.id);
            // jamais de maquette autour de celui qui est à bord
            if (vrai || entite != null && mc.player != null && mc.player.getVehicle() == entite) {
                n.vraiAvant = true;
                continue;
            }
            Quaternionf q = new Quaternionf();
            if (n.vraiAvant) {
                n.vraiAvant = false;
                // le vrai vaisseau vient de disparaître : l'image lointaine part d'où il était
                if (entite != null) {
                    ShipTransform t = entite.getTransform();
                    Vector3d ici = new Vector3d(t.position());
                    if (tranche.isPresent()) ici.y = SpaceSlices.toGlobalY(tranche.getAsInt(), ici.y);
                    n.suivi.caler(maintenant, ici, new Quaternionf(t.rotation()));
                }
            }
            n.suivi.lire(maintenant, partiel, p, q);
            double y = tranche.isPresent() ? SpaceSlices.toLocalY(tranche.getAsInt(), p.y) : p.y;
            // position = centre de masse ; on vise le centre de la coque
            com.set(n.maillage.centreX - n.cx, n.maillage.centreY - n.cy, n.maillage.centreZ - n.cz);
            q.transform(com);
            double mx = p.x + com.x - cam.x, my = y + com.y - cam.y, mz = p.z + com.z - cam.z;
            double d = Math.sqrt(mx * mx + my * my + mz * mz);
            if (d > r.distanceVaisseaux + 64 || d < n.maillage.rayon * 0.7) continue;
            double plat = Math.max(Math.sqrt(mx * mx + mz * mz), Math.abs(my));
            double k = Math.min(1, limite / Math.max(1, plat));
            double rayon = n.maillage.rayon * k;
            if (!champ.isVisible(new AABB(cam.x + mx * k - rayon, cam.y + my * k - rayon, cam.z + mz * k - rayon, cam.x + mx * k + rayon, cam.y + my * k + rayon, cam.z + mz * k + rayon))) continue;
            if (Relief.PRESENT && d - n.maillage.rayon > vue) {   // coque en partie dans la vue : rien de DH ne peut la cacher
                if (Util.getMillis() - n.verifie > 400) {
                    n.verifie = Util.getMillis();
                    Relief.verifier(level, cam, mx, my, mz, d, n.maillage.rayon, b -> n.cache = b);
                }
                if (n.cache) {
                    caches++;
                    continue;
                }
            }
            double pixels = focale / d;
            int niveau = 0;
            while (niveau < Maillage.NIVEAUX - 1 && (2 << niveau) * pixels <= seuil) niveau++;
            while (niveau < Maillage.NIVEAUX - 1 && faces + n.maillage.niveaux[niveau].faces() > FACES_MAX) niveau++;
            Maillage.Niveau nv = n.maillage.niveaux[niveau];
            while (nv.faces() == 0 && niveau > 0) nv = n.maillage.niveaux[--niveau];
            faces += nv.faces();
            // caméra dans le repère du vaisseau, pour ne pas dessiner les faces de dos
            Vector3d local = new Vector3d(cam.x - p.x, cam.y - y, cam.z - p.z);
            new Quaternionf(q).conjugate().transform(local);
            com.set(-n.cx, -n.cy, -n.cz);
            q.transform(com);
            Matrix3f rot = new Matrix3f().rotation(q);
            liste.add(new Dessin(nv, rot, (float) ((p.x - cam.x + com.x) * k), (float) ((y - cam.y + com.y) * k), (float) ((p.z - cam.z + com.z) * k), (float) k,
                new float[] {(float) local.x + n.cx, (float) local.y + n.cy, (float) local.z + n.cz}, lumieres(level.cardinalLighting()),
                (float) (mx * k), (float) (my * k), (float) (mz * k), (float) (n.forme.tailleX() / 2.0 * k), (float) (n.forme.tailleY() / 2.0 * k), (float) (n.forme.tailleZ() / 2.0 * k), q));
        }
        dessins = List.copyOf(liste);
        facesDernieres = faces;
        naviresDerniers = liste.size();
        cachesDerniers = caches;
        nanosExtraction += System.nanoTime() - debut;
        images++;
    }

    private static float[] lumieres(CardinalLighting l) {
        return new float[] {l.west(), l.east(), l.down(), l.up(), l.north(), l.south()};
    }

    /** Ombrage d'une face inclinée : moyenne des ombrages des axes, pondérée par le carré de la normale. */
    private static float ombre(float x, float y, float z, float[] l) {
        return x * x * l[x > 0 ? 1 : 0] + y * y * l[y > 0 ? 3 : 2] + z * z * l[z > 0 ? 5 : 4];
    }

    static void dessiner(LevelRenderContext ctx) {
        List<Dessin> navires = dessins;
        if (navires.isEmpty()) return;
        TextureAtlasSprite blanc = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS).getSprite(BLANC);
        float u = (blanc.getU0() + blanc.getU1()) / 2, v = (blanc.getV0() + blanc.getV1()) / 2;
        PoseStack pile = ctx.poseStack();
        ctx.submitNodeCollector().submitCustomGeometry(pile, RenderTypes.solidMovingBlock(), (pose, tampon) -> {
            long debut = System.nanoTime();
            for (Dessin d : navires) emettre(d, tampon, u, v);
            nanosEmission += System.nanoTime() - debut;
        });
    }

    private static void emettre(Dessin d, VertexConsumer b, float u, float v) {
        float[] s = d.niveau.sommets(), n = d.niveau.normales();
        int[] c = d.niveau.couleurs();
        Matrix3f m = d.rotation;
        float k = d.echelle;
        float m00 = m.m00 * k, m01 = m.m01 * k, m02 = m.m02 * k, m10 = m.m10 * k, m11 = m.m11 * k, m12 = m.m12 * k, m20 = m.m20 * k, m21 = m.m21 * k, m22 = m.m22 * k;
        for (int i = 0; i < c.length; i++) {
            float nx = n[i * 3], ny = n[i * 3 + 1], nz = n[i * 3 + 2];
            int o = i * 12;
            if ((d.cam[0] - s[o]) * nx + (d.cam[1] - s[o + 1]) * ny + (d.cam[2] - s[o + 2]) * nz <= 0) continue;
            float wx = m.m00 * nx + m.m10 * ny + m.m20 * nz, wy = m.m01 * nx + m.m11 * ny + m.m21 * nz, wz = m.m02 * nx + m.m12 * ny + m.m22 * nz;
            int couleur = ARGB.scaleRGB(c[i], ombre(wx, wy, wz, d.ombres));
            for (int a = 0; a < 4; a++, o += 3) {
                float x = s[o], y = s[o + 1], z = s[o + 2];
                b.addVertex(m00 * x + m10 * y + m20 * z + d.x, m01 * x + m11 * y + m21 * z + d.y, m02 * x + m12 * y + m22 * z + d.z,
                    couleur, u, v, OverlayTexture.NO_OVERLAY, LightCoordsUtil.FULL_SKY, wx, wy, wz);
            }
        }
    }

    static void boites(Boites.Sortie s) {
        for (Dessin d : dessins) s.ajouter(d.bx, d.by, d.bz, d.demiX, d.demiY, d.demiZ, d.q);
    }

    /** Des images lointaines sont à l'écran. */
    static boolean enDessine() {
        return !dessins.isEmpty();
    }

    public static String etat() {
        String s = String.format(java.util.Locale.ROOT, "Horizon client : %d vaisseaux connus, %d dessinés, %d cachés par le relief, %d faces, %.3f + %.3f ms par image, %d images hors chunks",
            NAVIRES.size(), naviresDerniers, cachesDerniers, facesDernieres,
            images == 0 ? 0 : nanosExtraction / 1e6 / images, images == 0 ? 0 : nanosEmission / 1e6 / images, HorsChunks.gardees);
        nanosExtraction = nanosEmission = images = 0;
        HorsChunks.gardees = 0;
        return s;
    }
}
