package fr.scaddons.creatif.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.attach.ShipAttachable;
import fr.scaddons.creatif.baton.BatonPayloads;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Rayon courbe entre le bâton et le point saisi, avec sa lueur et ses arcs. Rien n'est calculé quand personne ne porte. */
final class BatonRendu {
    private BatonRendu() {}

    private static final int SEGMENTS = 28;

    /** Lentille et axe du bâton à la dernière image : repère de la vue en première personne, du monde sinon. */
    private record Lentille(boolean premiere, double x, double y, double z, Vector3f axe, long quand) {}
    private static final Map<Integer, Lentille> LENTILLES = new HashMap<>();
    /** Lentilles vues en troisième personne cette image, encore relatives à la caméra. */
    private static final Map<Integer, Lentille> FRAICHES = new HashMap<>();
    private static final Matrix4f VUE = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    /** Images où un rayon a été dessiné : lu par les essais. */
    static int dessines;
    /** Départ du rayon en première personne, à l'écran (tangentes : droite, haut) : lu par les essais. */
    static float ecranX, ecranY;
    /** Courbe du porteur regardé (son numéro), relative à la caméra : lue par les essais. */
    static int porteurVu = -1;
    static Vector3f[] trace;
    /** Main dessinée par Iris : sa lueur est dessinée ici, avec le rayon. */
    private static BatonLueur.Vu mainVu;
    private static final Matrix4f MAIN = new Matrix4f();
    private static long mainQuand;

    static void main(BatonLueur.Vu vu, Matrix4f m) {
        mainVu = vu;
        MAIN.set(m);
        mainQuand = Util.getMillis();
    }

    static void init() {
        Lueur.init();
        LevelRenderEvents.COLLECT_SUBMITS.register(BatonRendu::dessiner);
    }

    /** {@code p} et {@code axe} : relatifs à la caméra, axes du monde. */
    static void lentille(int joueur, boolean premiere, Vector3f p, Vector3f axe) {
        long t = Util.getMillis();
        if (premiere) {
            // Iris dessine la main lui-même, déjà dans le repère de la vue ; le jeu, lui, dans les axes du monde.
            boolean vue = Lueur.mainIris();
            Vector3f v = vue ? p : VUE.transformPosition(p, new Vector3f());
            LENTILLES.put(joueur, new Lentille(true, v.x, v.y, v.z, vue ? new Vector3f(axe) : VUE.transformDirection(axe, new Vector3f()), t));
        } else {
            // Les personnages sont préparés avant dessiner() : la caméra de cette image n'est pas encore connue ici.
            FRAICHES.put(joueur, new Lentille(false, p.x, p.y, p.z, new Vector3f(axe), t));
        }
    }

    private static void dessiner(LevelRenderContext ctx) {
        if (BatonClient.PORTES.isEmpty() && BatonClient.ECLAIRS.isEmpty()) {
            if (!LENTILLES.isEmpty()) LENTILLES.clear();
            if (!Eclairage.sombre()) Eclairage.vider();
            if (!FRAICHES.isEmpty()) FRAICHES.clear();
            mainVu = null;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        CameraRenderState cam = ctx.levelState().cameraRenderState;
        VUE.set(cam.viewRotationMatrix);
        camera = cam.pos;
        FRAICHES.forEach((j, l) -> LENTILLES.put(j, new Lentille(false, camera.x + l.x, camera.y + l.y, camera.z + l.z, l.axe, l.quand)));
        FRAICHES.clear();
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Eclairage.vider();
        Eclairage.Lot lot = new Eclairage.Lot();
        List<BatonClient.Porteur> porteurs = new ArrayList<>(BatonClient.PORTES.values());
        if (porteurs.size() > 1) porteurs.sort(Comparator.comparingDouble(p -> mc.level.getEntity(p.etat.joueur()) instanceof Player j ? j.distanceToSqr(camera) : 1.0e9));
        for (BatonClient.Porteur p : porteurs) {
            if (!(mc.level.getEntity(p.etat.joueur()) instanceof Player joueur)) continue;
            Vector3f prise = prise(mc, p.etat, pt);
            if (prise == null) continue;
            Vec3 regard = joueur.getViewVector(pt), oeil = joueur.getEyePosition(pt).subtract(camera);
            Vector3f a = new Vector3f((float) regard.x, (float) regard.y, (float) regard.z), o = new Vector3f((float) oeil.x, (float) oeil.y, (float) oeil.z);
            Vector3f axe = new Vector3f(), lentille = placer(p.etat.joueur(), cam, axe);
            if (lentille == null) {
                axe.set(a);
                lentille = new Vector3f(o).fma(0.8F, a).add(0, -0.3F, 0);
            }
            Vector3f depart = lentille;
            if (joueur == mc.player && mc.options.getCameraType().isFirstPerson()) {
                Vector3f e = VUE.transformPosition(depart, new Vector3f());
                ecranX = e.x / -e.z;
                ecranY = e.y / -e.z;
                lueurMain(ctx, cam, p.etat.joueur());
            }
            float distance = p.etat.distance(), charge = BatonClient.charge(p), pousse = Math.min(1.0F, (Util.getMillis() - p.debut) / 120.0F);
            ctx.submitNodeCollector().submitCustomGeometry(new PoseStack(), Lueur.type(),
                (pose, c) -> rayon(c, depart, axe, a, o, distance, prise, pousse, charge, joueur.getId()));
            dessines++;
            eclairer(mc, ctx, p, joueur, depart, prise, o, lot, pt, pousse, charge);
        }
        for (BatonClient.Eclair e : BatonClient.ECLAIRS) {
            Vector3f prise = prise(mc, e.etat(), pt);
            float k = (Util.getMillis() - e.debut()) / (float) BatonClient.ECLAIR;
            if (prise == null || k >= 1.0F) continue;
            ctx.submitNodeCollector().submitCustomGeometry(new PoseStack(), Lueur.type(),
                (pose, c) -> eclair(c, prise, k, e.etat().phase() == BatonPayloads.LANCE));
        }
    }

    /** Lueur et arcs des pinces : ramenés tout près de l'œil, même place à l'écran, pour passer devant la main dessinée par Iris. */
    private static void lueurMain(LevelRenderContext ctx, CameraRenderState cam, int joueur) {
        Lentille l = LENTILLES.get(joueur);
        BatonLueur.Vu vu = mainVu;
        if (vu == null || l == null || !l.premiere || !Lueur.shaders() || Util.getMillis() - mainQuand > 250) return;
        float k = champ(cam), pres = 0.075F / Math.max(0.1F, (float) -l.z);
        Matrix4f m = new Matrix4f().scaling(pres).mul(VUE.invert(new Matrix4f())).scale(k, k, 1).mul(MAIN);
        ctx.submitNodeCollector().submitCustomGeometry(new PoseStack(), Lueur.type(), (pose, c) -> BatonLueur.dessiner(c, vu, m));
    }

    /** La main a son propre champ de vision : facteur qui garde le même point à l'écran dans celui du monde. */
    private static float champ(CameraRenderState cam) {
        return (float) (1.0 / Math.abs(cam.projectionMatrix.m11()) / Math.tan(Math.toRadians(cam.hudFov) / 2));
    }

    /** Part de la lueur gardée sous un pack de shaders : en pleine lumière, un voile violet ne ferait qu'assombrir le mur. */
    private static float nuit(Minecraft mc, Vec3 p) {
        if (!Lueur.shaders()) return 1.0F;
        return Math.clamp((13 - mc.level.getMaxLocalRawBrightness(net.minecraft.core.BlockPos.containing(p))) / 6.0F, 0.0F, 1.0F);
    }

    private static final int PORTEE = 48, VIOLET = 0x9A66F2;

    /** Lumière jetée autour de la lentille et du point de prise : terrain, coque portée, vaisseau où se tient le porteur, personnages. */
    private static void eclairer(Minecraft mc, LevelRenderContext ctx, BatonClient.Porteur p, Player joueur, Vector3f lentille, Vector3f prise, Vector3f oeil,
            Eclairage.Lot lot, float pt, float pousse, float charge) {
        float force = pousse * (0.42F + 0.2F * charge) * (1.0F + 0.05F * (float) Math.sin(Util.getMillis() % 100_000 / 1000.0F * 23));
        Vec3 cam = camera, l = cam.add(lentille.x, lentille.y, lentille.z);
        ShipEntity porte = ShipManager.get(mc.level).byId(p.etat.vaisseau());
        if (porte == null || !(porte.getClientExtension() instanceof ClientShipState etat)) return;
        var repere = etat.renderTransform(pt);
        // Un peu en avant de la coque, du côté du porteur : posée dessus, elle ne l'éclairerait pas.
        if (p.lampe == null) {
            Vec3 vers = repere.toLocalDir(new Vec3(oeil.x - prise.x, oeil.y - prise.y, oeil.z - prise.z).normalize());
            Vector3fc g = p.etat.prise();
            p.lampe = new Vector3f(g).add((float) vers.x * 0.8F, (float) vers.y * 0.8F, (float) vers.z * 0.8F);
        }
        Vec3 s = repere.toWorld(new Vec3(p.lampe.x, p.lampe.y, p.lampe.z));
        Eclairage.lampe(l, 9 + 3 * charge);
        Eclairage.lampe(s, 11 + 3 * charge);
        ShipEntity bord = ShipAttachable.isAttached(joueur) ? ShipManager.get(mc.level).byId(ShipAttachable.of(joueur).shipId) : null;
        float fl = force * nuit(mc, l), fs = force * nuit(mc, s);
        boolean voit = fl > 0.01F && l.distanceToSqr(cam) < PORTEE * PORTEE, voitPrise = fs > 0.01F && s.distanceToSqr(cam) < PORTEE * PORTEE;
        if (!voit && !voitPrise) return;
        ctx.submitNodeCollector().submitCustomGeometry(new PoseStack(), Lueur.type(), (pose, c) -> {
            if (voit) {
                p.lentille.monde(c, lot, mc.level, l, cam, VIOLET, fl * 0.8F);
                if (bord != null && bord.getClientExtension() instanceof ClientShipState b) {
                    Vec3 q = b.renderTransform(pt).toLocal(l);
                    p.lentille.coque(c, lot, bord, b, pt, new Vector3f((float) q.x, (float) q.y, (float) q.z), cam, VIOLET, fl * 0.8F);
                }
            }
            if (voitPrise) {
                p.prise.coque(c, lot, porte, etat, pt, p.lampe, cam, VIOLET, fs);
                p.prise.monde(c, lot, mc.level, s, cam, VIOLET, fs * 0.8F);
            }
        });
    }

    private static Vector3f prise(Minecraft mc, BatonPayloads.Etat e, float pt) {
        ShipEntity ship = ShipManager.get(mc.level).byId(e.vaisseau());
        if (ship == null) return null;
        Vector3fc g = e.prise();
        Vec3 p = (ship.getClientExtension() instanceof ClientShipState s ? s.renderTransform(pt) : ship.getTransform())
            .toWorld(new Vec3(g.x(), g.y(), g.z())).subtract(camera);
        return new Vector3f((float) p.x, (float) p.y, (float) p.z);
    }

    /** Lentille relative à la caméra, ou null si le bâton n'a pas été dessiné récemment (porteur caché, hors champ). */
    private static Vector3f placer(int joueur, CameraRenderState cam, Vector3f axe) {
        Lentille l = LENTILLES.get(joueur);
        if (l == null || Util.getMillis() - l.quand > 250) return null;
        if (!l.premiere) {
            axe.set(l.axe);
            return new Vector3f((float) (l.x - camera.x), (float) (l.y - camera.y), (float) (l.z - camera.z));
        }
        float k = champ(cam);
        Matrix4f inverse = VUE.invert(new Matrix4f());
        inverse.transformDirection(l.axe, axe);
        return inverse.transformPosition(new Vector3f((float) l.x * k, (float) l.y * k, (float) l.z));
    }

    /** Courbe du rayon : part dans l'axe du bâton, suit le regard, finit au point saisi. */
    static Vector3f[] courbe(Vector3f depart, Vector3f axe, Vector3f regard, Vector3f o, float distance, Vector3f prise, float pousse) {
        Vector3f c1 = new Vector3f(depart).fma(0.3F, axe).fma(depart.distance(prise) * 0.34F, regard), c2 = new Vector3f(o).fma(distance * 0.74F, regard);
        retenir(c1, depart, o, prise);
        retenir(c2, depart, o, prise);
        Vector3f[] p = new Vector3f[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            float u = i / (float) SEGMENTS * pousse, w = 1 - u;
            p[i] = new Vector3f().fma(w * w * w, depart).fma(3 * w * w * u, c1).fma(3 * w * u * u, c2).fma(u * u * u, prise);
        }
        return p;
    }

    /**
     * Vu par le porteur, le rayon ne dépasse jamais le point saisi et ne s'écarte pas trop du trait bâton-prise. Sans cela, quand on tourne un
     * vaisseau long, la prise quitte le regard pour de bon : le rayon allait au regard puis revenait en épingle.
     */
    private static void retenir(Vector3f c, Vector3f depart, Vector3f o, Vector3f prise) {
        Vector3f f = new Vector3f(prise).sub(o), d = new Vector3f(depart).sub(o), v = new Vector3f(c).sub(o);
        float loin = f.length();
        if (loin < 0.1F) return;
        f.div(loin);
        // Bâton et prise à plus de 80° l'un de l'autre : trait droit, le plan de vue n'a plus de sens.
        float pd = d.dot(f), pv = Math.clamp(v.dot(f), 0.05F, loin * 0.9F);
        if (pd < 0.17F * d.length() || v.dot(f) < 0.17F * v.length()) {
            c.set(depart).lerp(prise, 0.5F);
            return;
        }
        d.div(pd).sub(f);
        v.div(v.dot(f)).sub(f);
        float corde = d.length();
        if (corde < 1.0E-3F) {
            c.set(o).fma(pv, f);
            return;
        }
        d.div(corde);
        float x = v.dot(d), y;
        v.fma(-x, d);
        y = v.length();
        if (y > 0.4F * corde) v.mul(0.4F * corde / y);
        c.set(o).fma(pv, f.fma(Math.clamp(x, 0.0F, corde), d).add(v));
    }

    /** {@code a} : regard, {@code o} : œil. Le rayon part dans l'axe du regard et plie vers le vaisseau tant qu'il traîne. */
    private static void rayon(VertexConsumer c, Vector3f depart, Vector3f axe, Vector3f a, Vector3f o, float distance, Vector3f prise, float pousse,
            float charge, int graine) {
        float l = depart.distance(prise), t = Util.getMillis() % 100_000 / 1000.0F, gros = 1.0F + 0.5F * charge;
        Vector3f[] p = courbe(depart, axe, a, o, distance, prise, pousse), fil = new Vector3f[SEGMENTS + 1];
        if (graine == porteurVu) trace = p;
        for (int i = 0; i <= SEGMENTS; i++) {
            float e = i > 0 && i < SEGMENTS ? 0.07F * gros : 0.0F;
            fil[i] = new Vector3f(p[i]).add((float) Math.sin(i * 1.1 - t * 22) * e, (float) Math.cos(i * 1.1 - t * 22) * e, (float) Math.sin(i * 0.9 + t * 18) * e);
        }
        Traits.Largeur onde = u -> gros * (1 + 0.16F * (float) Math.sin(u * 34 - t * 26)) * (0.35F + 0.65F * Math.min(1, u * 5));
        Traits.ruban(c, p, u -> 0.30F * onde.a(u), 0x6A35D8, 0.75F, true);
        Traits.ruban(c, p, u -> 0.13F * onde.a(u), 0xA877F0, 1.0F, true);
        Traits.ruban(c, p, u -> 0.036F * onde.a(u), 0xF3EAFF, 1.0F, false);
        Traits.ruban(c, fil, u -> 0.012F, 0xD9BCFF, 0.8F, false);
        if (pousse < 1.0F) return;
        // Au point saisi seulement : lueur avancée vers la caméra pour ne pas être coupée par la coque, arcs qui courent dessus.
        Vector3f g = new Vector3f(prise).sub(new Vector3f(prise).normalize(Math.min(0.6F, prise.length() * 0.2F)));
        Traits.lueur(c, g, 1.25F + 0.15F * (float) Math.sin(t * 14) + 0.6F * charge, 0x7A45E0, 0.7F);
        Traits.lueur(c, g, 0.6F + 0.05F * (float) Math.sin(t * 40), 0xA877F0, 0.7F);
        Traits.lueur(c, g, 0.28F, 0xF3EAFF, 0.9F);
        Random h = new Random(Util.getMillis() / 66 * 17 + graine);
        for (int i = 0; i < 5; i++) {
            Vector3f d = new Vector3f(h.nextFloat() - 0.5F, h.nextFloat() - 0.5F, h.nextFloat() - 0.5F).normalize(0.8F + h.nextFloat() * 0.9F);
            Traits.arc(c, g, d.add(g), h, 0.3F, 0.02F, 1.0F);
        }
    }

    /** Vaisseau figé ou lancé : anneau bref au point de prise. */
    private static void eclair(VertexConsumer c, Vector3f prise, float k, boolean lance) {
        Vector3f g = new Vector3f(prise).sub(new Vector3f(prise).normalize(Math.min(0.5F, prise.length() * 0.2F)));
        Vector3f u = new Vector3f(0, 1, 0).cross(g).normalize(), v = new Vector3f(g).normalize().cross(u);
        if (!u.isFinite()) return;
        Random h = new Random(Util.getMillis() / 40);
        float r = (lance ? 0.5F + 2.2F * k : 0.3F + 0.9F * k);
        Vector3f[] p = new Vector3f[29];
        for (int i = 0; i < 29; i++) {
            double t = i / 28.0 * Math.PI * 2;
            float q = r + (i % 28 == 0 ? 0 : (h.nextFloat() - 0.5F) * 0.22F);
            p[i] = new Vector3f(g).fma((float) Math.cos(t) * q, u).fma((float) Math.sin(t) * q, v);
        }
        Traits.ruban(c, p, x -> 0.16F, 0x8A55EC, 1 - k, true);
        Traits.ruban(c, p, x -> 0.035F, 0xF3EAFF, 1 - k, false);
        Traits.lueur(c, g, (lance ? 2.4F : 1.5F) * (1 - k), 0xF3EAFF, 0.8F * (1 - k));
    }
}
