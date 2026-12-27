package fr.scaddons.utilities.client;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.*;
import com.spacecraft.ship.math.ShipTransform;
import fr.scaddons.utilities.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.*;
import org.joml.*;

/** Ce que ce joueur voit des effets : l'état reçu du serveur et où en est chaque animation. Le dessin est dans Rendu. */
public final class Effets implements ClientModInitializer {
    static final Map<Integer, Bouclier> BOUCLIERS = new HashMap<>(); static final Map<Cle, Champ> CHAMPS = new HashMap<>(); static ClientLevel monde;
    record Cle(int vaisseau, BlockPos commande) { }
    /** Le point du vaisseau le plus près du joueur : un grand vaisseau s'entend aussi de sa proue. */
    static Vec3 plusPres(ShipEntity v) { Vec3 o = Minecraft.getInstance().gameRenderer.mainCamera().position(); AABB b = v.getWorldBounds(); return new Vec3(java.lang.Math.clamp(o.x, b.minX, b.maxX), java.lang.Math.clamp(o.y, b.minY, b.maxY), java.lang.Math.clamp(o.z, b.minZ, b.maxZ)); }
    static double secondes(long depuis) { return (System.nanoTime() - depuis) / 1e9; }

    @Override public void onInitializeClient() {
        Modeles.enregistrer(); for (ModuleMenu.Sorte s : ModuleMenu.Sorte.values()) if (s == ModuleMenu.Sorte.JUKEBOX) MenuScreens.<ModuleMenu, EcranJukebox>register(ModuleMenu.typeDe(s), EcranJukebox::new); else MenuScreens.<ModuleMenu, Ecran>register(ModuleMenu.typeDe(s), Ecran::new); HudElementRegistry.addLast(Utilities.id("bouclier"), (g, d) -> Temoin.dessiner(g));
        ClientPlayNetworking.registerGlobalReceiver(Envois.Micro.TYPE, (p, c) -> { suivre(c.client().level); MicroEnMain.recevoir(p); }); ClientPlayNetworking.registerGlobalReceiver(Envois.Sonne.TYPE, (p, c) -> { suivre(c.client().level); SonDeSono.jouer(p); });
        ClientPlayNetworking.registerGlobalReceiver(Envois.Temoin.TYPE, (p, c) -> Temoin.recevoir(p));
        ClientPlayNetworking.registerGlobalReceiver(ModuleMenu.Infos.TYPE, (p, c) -> { if (c.player().containerMenu instanceof ModuleMenu m && m.containerId == p.menu()) m.infos = p.t(); });
        ClientPlayNetworking.registerGlobalReceiver(ModuleMenu.Contenu.TYPE, (p, c) -> { if (c.player().containerMenu instanceof ModuleMenu m && m.containerId == p.menu()) m.contenu = p; });
        ClientPlayNetworking.registerGlobalReceiver(Envois.Visuel.TYPE, (p, c) -> { suivre(c.client().level); Modules.recevoir(p); });
        ClientPlayNetworking.registerGlobalReceiver(Envois.Etat.TYPE, (p, c) -> { suivre(c.client().level); if (p.sorte() == Envois.CAMOUFLAGE) { if (Camouflage.ordre(p.vaisseau(), p.valeur() > .5F) && vaisseau(p.vaisseau()) != null) Sons.jouer(p.valeur() > .5F ? "camouflage.cache" : "camouflage.montre", plusPres(vaisseau(p.vaisseau())), .8F, 1); } else BOUCLIERS.computeIfAbsent(p.vaisseau(), Bouclier::new).recevoir(p.valeur()); });
        ClientPlayNetworking.registerGlobalReceiver(Envois.Chocs.TYPE, (p, c) -> { suivre(c.client().level); Bouclier b = BOUCLIERS.get(p.vaisseau()); if (b != null) for (Envois.Choc x : p.chocs()) b.choc(x); });
        ClientPlayNetworking.registerGlobalReceiver(Envois.Champ.TYPE, (p, c) -> { suivre(c.client().level); Modules.recevoir(p); Cle k = new Cle(p.vaisseau(), p.commande()); Champ h = CHAMPS.get(k); if (h != null && !h.meme(p)) { h.jeter(); h = null; } if (h == null) { if (p.etat() != Envois.CHAMP_TENDU) { CHAMPS.remove(k); return; } CHAMPS.put(k, h = new Champ(p)); } h.recevoir(p.etat()); });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> c.execute(() -> suivre(null)));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((l, k) -> Modules.ARRIVES.put(net.minecraft.world.level.ChunkPos.pack(k.getPos().x(), k.getPos().z()), l.getGameTime() + 10));
        ClientTickEvents.END_CLIENT_TICK.register(c -> { suivre(c.level); if (c.level != null) Modules.revoirLumiere(c.level); if (c.level != null && c.level.getGameTime() % 100 == 0) { Formes.menage(c.level); CHAMPS.values().removeIf(h -> { if (!h.fini() && (h.p.vaisseau() >= 0 || c.gameRenderer.mainCamera().position().distanceTo(Vec3.atCenterOf(h.p.a())) < 230)) return false; h.jeter(); return true; }); } if (Rendu.panne && c.level != null && !c.isPaused()) secours(c.level); });
    }
    /** Nouveau monde : tout ce qu'on savait de l'ancien est oublié, le serveur renvoie l'état de ce qui est proche. */
    static void suivre(ClientLevel l) { if (l == monde) return; monde = l; BOUCLIERS.clear(); CHAMPS.values().forEach(Champ::jeter); CHAMPS.clear(); Camouflage.oublier(); Modules.oublier(); Temoin.oublier(); MicroEnMain.oublier(); Formes.menage(null); }

    static ShipEntity vaisseau(int id) { return monde == null ? null : ShipManager.get(monde).byId(id); }
    static ShipTransform pose(ShipEntity v, float p) { return v.getClientExtension() instanceof ClientShipState s ? s.renderTransform(p) : v.getTransform(); }

    static final class Bouclier {
        final int id; float valeur = Envois.AUCUN, montree = 1; private boolean connu; long naissance, rupture; final List<Choc> chocs = new ArrayList<>(); Vector3f centre; private boolean centreVoulu;
        /** place : sur la bulle, trouvée au premier dessin. */
        static final class Choc { final Vector3f bloc; Vector3f place; final float force; final long t = System.nanoTime(); Choc(Envois.Choc c) { bloc = new Vector3f(c.x(), c.y(), c.z()); force = c.force(); } }
        Bouclier(int id) { this.id = id; }
        void recevoir(float v) {
            long t = System.nanoTime();
            if (v > 0 && valeur <= 0) { naissance = connu ? t : t - 60_000_000_000L; rupture = 0; montree = v; }
            if (v == Envois.ROMPU && valeur > 0) { rupture = t; centreVoulu = true; }
            if (connu && valeur <= 0 && v > 0) son("bouclier.leve", .8F); if (v == Envois.ROMPU && valeur > 0) son("bouclier.rompu", 1); valeur = v; connu = true;
        }
        private void son(String n, float f) { ShipEntity v = vaisseau(id); if (v != null) Sons.jouer(n, plusPres(v), f, 1); }
        void choc(Envois.Choc c) { son("bouclier.choc", java.lang.Math.min(1, c.force())); if (chocs.size() >= 8) chocs.removeFirst(); chocs.add(new Choc(c)); if (Rendu.panne) { ShipEntity v = vaisseau(id); if (v != null) { Vec3 q = v.getTransform().toWorld(new Vec3(c.x(), c.y(), c.z())); for (int i = 0; i < 8; i++) monde.addParticle(ParticleTypes.ELECTRIC_SPARK, q.x, q.y, q.z, monde.getRandom().nextGaussian() * .3, monde.getRandom().nextGaussian() * .3, monde.getRandom().nextGaussian() * .3); } } }
        boolean visible(float longueur) { return valeur > 0 || rupture != 0 && secondes(rupture) < 1.6 + longueur / 60; }
        /** Point de départ de la rupture : le dernier choc. */
        Vector3f depart(Vector3f defaut) { if (centreVoulu || centre == null) { centreVoulu = false; centre = chocs.isEmpty() || chocs.getLast().place == null ? defaut : chocs.getLast().place; } return centre; }
    }

    /** Un champ de force : repère local = coin de l'ouverture, x et y dans le plan, z vers la face. */
    static final class Champ {
        /** La nappe entre dans la case du rail jusqu'à l'émetteur (4,6/16 au-dessus du mur), entre les deux carters. */
        private static final float RAIL = 1 - 4.6F / 16;
        final Envois.Champ p; final Voile voile; final float l, h; private final Vector3d coin = new Vector3d(), ax = new Vector3d(), ay = new Vector3d(), az = new Vector3d(); private byte etat; long depuis, cede; float cedeMontre; private float reste; private long image;
        final Rendu.Maillage maillage = new Rendu.Maillage(); boolean aEnvoyer = true;
        private static final class Mobile { float[] avant, apres; float vitesse; long vu; Voile.Forme forme; }
        private final Map<Integer, Mobile> mobiles = new HashMap<>();
        Champ(Envois.Champ p) {
            this.p = p; Direction.Axis n = p.face().getAxis(), x = n == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X, y = n == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y; BlockPos a = p.a(), b = p.b();
            l = java.lang.Math.max(1, b.get(x) - a.get(x) - 1) + 2 * RAIL; h = java.lang.Math.max(1, b.get(y) - a.get(y) - 1) + 2 * RAIL; coin.set(a.getX(), a.getY(), a.getZ()); axe(ax, x); axe(ay, y); ax.cross(ay, az); coin.fma(1 - RAIL, ax).fma(1 - RAIL, ay).add(java.lang.Math.abs(az.x) * .5, java.lang.Math.abs(az.y) * .5, java.lang.Math.abs(az.z) * .5); voile = new Voile(0, 0, l, h); depuis = System.nanoTime() - 60_000_000_000L; etat = Envois.CHAMP_TENDU;
        }
        private static void axe(Vector3d v, Direction.Axis a) { v.set(a == Direction.Axis.X ? 1 : 0, a == Direction.Axis.Y ? 1 : 0, a == Direction.Axis.Z ? 1 : 0); }
        boolean meme(Envois.Champ q) { return p.a().equals(q.a()) && p.b().equals(q.b()) && p.face() == q.face(); }
        void jeter() { maillage.jeter(); }
        void recevoir(byte e) {
            long t = System.nanoTime(); if (e == etat) return;
            if (e == Envois.CHAMP_CEDE) cede = t; else if (e == Envois.CHAMP_ETEINT) depuis = t; else if (etat == Envois.CHAMP_ETEINT || dechirure() > 0) depuis = t;
            son(e == Envois.CHAMP_TENDU ? "champ.allume" : e == Envois.CHAMP_CEDE ? "champ.cede" : "champ.coupe", .7F); etat = e;
        }
        private void son(String n, float f) { Vec3 q = new Vec3(coin.x + ax.x * l / 2 + ay.x * h / 2, coin.y + ax.y * l / 2 + ay.y * h / 2, coin.z + ax.z * l / 2 + ay.z * h / 2); if (p.vaisseau() >= 0) { ShipEntity v = vaisseau(p.vaisseau()); if (v == null) return; q = v.getTransform().toWorld(q); } Sons.jouer(n, q, f, 1); }
        double panne() { return etat == Envois.CHAMP_CEDE ? secondes(cede) : 0; }
        float dechirure() { return etat == Envois.CHAMP_CEDE ? (float) java.lang.Math.max(0, panne() - 1.2) : 0; }
        boolean fini() { return etat == Envois.CHAMP_ETEINT && secondes(depuis) > 1 || dechirure() >= 1.25F; }
        float tension() { if (etat == Envois.CHAMP_CEDE) return 1; float t = java.lang.Math.clamp((float) (secondes(depuis) / (etat == Envois.CHAMP_ETEINT ? .8 : 1.3)), 0, 1); t = t * t * (3 - 2 * t); return etat == Envois.CHAMP_ETEINT ? 1 - t : t; }
        float vacille(double t) { return panne() > 0 && panne() < 1.3 ? .75F + .25F * Rendu.hasard((int) (t * 15)) : 1; }

        /** Repère local -> monde (coin et axes). Faux : le vaisseau qui porte ce champ n'est pas là. */
        boolean placer(float partiel, Vector3d o, Vector3d x, Vector3d y, Vector3d z) {
            if (p.vaisseau() < 0) { o.set(coin); x.set(ax); y.set(ay); z.set(az); return true; }
            ShipEntity v = vaisseau(p.vaisseau()); if (v == null) return false; ShipTransform t = pose(v, partiel); t.localToWorld(coin, o); t.localDirToWorld(ax, x); t.localDirToWorld(ay, y); t.localDirToWorld(az, z); return true;
        }

        void avancer(float partiel, Vector3d o, Vector3d x, Vector3d y, Vector3d z, double loin) {
            long t = System.nanoTime(); float dt = image == 0 ? 0 : (float) java.lang.Math.min(.1, (t - image) / 1e9); image = t; cedeMontre = panne() > 0 ? (float) java.lang.Math.min(1, panne() / .5) : java.lang.Math.max(0, cedeMontre - dt * 3); reste += dt; int pas = (int) (reste / Voile.PAS); reste -= pas * Voile.PAS; if (pas == 0) return;
            if (loin < 96 && tension() >= 1 && dechirure() == 0) reperer(partiel, o, x, y, z, t, pas * Voile.PAS); mobiles.values().removeIf(m -> m.vu != t); if (mobiles.isEmpty() && voile.repos) return;
            List<Voile.Objet> l = new ArrayList<>(mobiles.size());
            for (int i = 1; i <= pas; i++) { l.clear(); float k = i / (float) pas; for (Mobile m : mobiles.values()) { float[] a = new float[12]; for (int j = 0; j < 12; j++) a[j] = m.avant[j] + (m.apres[j] - m.avant[j]) * k; Voile.Forme f = m.forme; l.add(new Voile.Objet((u, v, w) -> f.a(a[0] + a[3] * u + a[6] * v + a[9] * w, a[1] + a[4] * u + a[7] * v + a[10] * w, a[2] + a[5] * u + a[8] * v + a[11] * w), m.vitesse)); } voile.pas(l); }
            for (Mobile m : mobiles.values()) m.avant = m.apres; aEnvoyer = true;
        }
        private void reperer(float partiel, Vector3d o, Vector3d x, Vector3d y, Vector3d z, long t, float dt) {
            float portee = .45F * voile.demi + .5F; Vector3d c = new Vector3d(o).fma(this.l / 2.0, x).fma(h / 2.0, y); double r = java.lang.Math.hypot(this.l, h) / 2 + portee; AABB zone = new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r); ShipEntity hote = p.vaisseau() < 0 ? null : vaisseau(p.vaisseau());
            for (ShipEntity v : ShipManager.get(monde).intersecting(zone.inflate(48))) { if (v == hote || v.isRemoved()) continue; Formes.Volume f = Formes.volume(v); if (f == null || !v.getWorldBounds().intersects(zone)) continue; ShipTransform q = pose(v, partiel);
                Vector3d a = q.worldToLocal(o, new Vector3d()), u = q.worldDirToLocal(x, new Vector3d()), w = q.worldDirToLocal(y, new Vector3d()), n = q.worldDirToLocal(z, new Vector3d()); noter(v.getId(), f, a, u, w, n, t, dt); }
            for (Entity e : monde.getEntities((Entity) null, zone, e -> !(e instanceof ShipEntity) && !e.isPassenger() && !e.isSpectator() && !e.isRemoved())) { AABB b = e.getBoundingBox(); float rx = (float) b.getXsize() / 2, ry = (float) b.getYsize() / 2; if (rx < .1F || rx > 8) continue; Vec3 q = e.getPosition(partiel); noter(e.getId(), Voile.boite(rx, ry, rx), new Vector3d(o).sub(q.x, q.y + ry, q.z), x, y, z, t, dt); }
        }
        private void noter(int id, Voile.Forme f, Vector3d a, Vector3d u, Vector3d v, Vector3d n, long t, float dt) {
            float[] m = {(float) a.x, (float) a.y, (float) a.z, (float) u.x, (float) u.y, (float) u.z, (float) v.x, (float) v.y, (float) v.z, (float) n.x, (float) n.y, (float) n.z}; Mobile b = mobiles.computeIfAbsent(id, k -> new Mobile()); b.forme = f; b.vu = t;
            if (b.avant != null) { float d = 0; for (int i = 0; i < 3; i++) d = java.lang.Math.max(d, java.lang.Math.abs(m[i] - b.avant[i])); if (d > 12) b.avant = null; }
            if (b.avant == null) { b.avant = m; b.vitesse = 0; } b.apres = m;
            // vitesse à travers le plan : recul de l'origine de l'objet le long de z
            float avant = -(b.avant[0] * b.avant[9] + b.avant[1] * b.avant[10] + b.avant[2] * b.avant[11]), apres = -(m[0] * m[9] + m[1] * m[10] + m[2] * m[11]); if (avant * apres < 0) son("champ.traverse", java.lang.Math.min(1, .35F + java.lang.Math.abs(b.vitesse) / 12)); b.vitesse += ((apres - avant) / dt - b.vitesse) * (1 - (float) java.lang.Math.exp(-dt / .05));
        }
    }

    /** Le dessin a échoué sur cette machine : quelques étincelles sur le bord du cadre, rien d'autre. */
    private static void secours(ClientLevel l) {
        if (l.getGameTime() % 4 != 0) return; Vector3d o = new Vector3d(), x = new Vector3d(), y = new Vector3d(), z = new Vector3d(); Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        for (Champ c : CHAMPS.values()) { if (c.fini() || !c.placer(1, o, x, y, z) || cam.distanceToSqr(o.x, o.y, o.z) > 48 * 48) continue; for (int i = 0; i < 4; i++) { float q = l.getRandom().nextFloat() * 2 * (c.l + c.h), u = q < c.l ? q : q < c.l + c.h ? c.l : q < 2 * c.l + c.h ? q - c.l - c.h : 0, v = q < c.l ? 0 : q < c.l + c.h ? q - c.l : q < 2 * c.l + c.h ? c.h : q - 2 * c.l - c.h; Vector3d d = new Vector3d(o).fma(u, x).fma(v, y); l.addParticle(ParticleTypes.ELECTRIC_SPARK, d.x, d.y, d.z, 0, 0, 0); } }
    }
}
