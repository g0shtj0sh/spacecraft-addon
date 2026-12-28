package fr.scaddons.horizon;

import com.spacecraft.forcefield.ForceFieldBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraft.space.slice.SpaceSliceLevels;
import com.spacecraft.space.slice.SpaceSlices;
import fr.scaddons.horizon.reseau.Paquets;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniondc;
import org.joml.Vector3dc;

/**
 * Serveur : une fiche par vaisseau (forme de la coque, pose), envoyée aux joueurs qui ont l'addon et sont assez près.
 * Rien n'est chargé ni réveillé pour ça : un vaisseau dans une zone non chargée garde sa dernière position connue.
 */
public final class ServiceHorizon {
    private static final int PERIODE = 2;
    private static final int GRACE_DISPARITION = 40;
    private static final double RAYON_PETIT = 16;
    private static final Map<UUID, Fiche> FICHES = new LinkedHashMap<>();
    private static final Map<UUID, Observateur> OBSERVATEURS = new HashMap<>();
    private static int prochainNumero = 1;
    private static long tick;
    private static int codagesEnCours;
    // mesures
    private static long nanos, passages, octetsFormes, octetsPoses, posesEnvoyees;
    private static long nanosMax;

    private ServiceHorizon() {}

    private static final class Fiche {
        final UUID id;
        final int numero = prochainNumero++;
        String monde;
        String dimension;
        ShipEntity vaisseau;
        boolean endormi;
        long vu;
        double x, y, z, yLocal;
        double rayon = 8;
        Paquets.Pose pose;
        /** Tick du dernier changement de pose : sert à n'envoyer que ce qui bouge. */
        long poseChangee;
        byte[] octets;
        int version;
        long blocsCodes = Long.MIN_VALUE;
        long peintureCodee = Long.MIN_VALUE;
        ShipBlockStorage stockageCode;
        long prochainCodage;
        boolean codage;
        Forme forme;
        int absenceVerifiee;

        Fiche(UUID id) {
            this.id = id;
        }
    }

    private static final class Observateur {
        String monde;
        int vaisseaux, joueurs;
        final Int2IntOpenHashMap versions = new Int2IntOpenHashMap();
        final Int2LongOpenHashMap poses = new Int2LongOpenHashMap();
        final IntOpenHashSet visibles = new IntOpenHashSet();
        final IntOpenHashSet silhouettes = new IntOpenHashSet();
        double credit = 256 << 10;
    }

    static void initialiser() {
        ServerPlayNetworking.registerGlobalReceiver(Paquets.Souhait.TYPE, (p, ctx) -> {
            Observateur o = OBSERVATEURS.computeIfAbsent(ctx.player().getUUID(), k -> new Observateur());
            o.vaisseaux = Math.clamp(p.vaisseaux(), 0, ReglagesServeur.MAX);
            o.joueurs = Math.clamp(p.joueurs(), 0, ReglagesServeur.MAX);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> OBSERVATEURS.remove(h.player.getUUID()));
        ServerLifecycleEvents.SERVER_STARTED.register(ServiceHorizon::charger);
        ServerLifecycleEvents.SERVER_STOPPING.register(ServiceHorizon::enregistrer);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            FICHES.clear();
            OBSERVATEURS.clear();
            codagesEnCours = 0;
        });
        ServerTickEvents.END_SERVER_TICK.register(ServiceHorizon::tick);
    }

    static String etat() {
        ReglagesServeur r = ReglagesServeur.get();
        long endormis = FICHES.values().stream().filter(f -> f.endormi).count();
        int cases = FICHES.values().stream().mapToInt(f -> f.forme == null ? 0 : f.forme.cases().length).sum();
        String s = String.format(java.util.Locale.ROOT, "Horizon : vaisseaux %d blocs, joueurs %d blocs, pseudos %s, endormis %s | %d fiches (%d endormies, %d cases de coque), %d observateurs | "
                + "%.3f ms par passage (max %.2f), formes %d Kio, poses %d (%d Kio)",
            r.distanceVaisseaux, r.distanceJoueurs, r.pseudos ? "oui" : "non", r.vaisseauxEndormis ? "oui" : "non", FICHES.size(), endormis, cases, OBSERVATEURS.size(),
            passages == 0 ? 0 : nanos / 1e6 / passages, nanosMax / 1e6, octetsFormes >> 10, posesEnvoyees, octetsPoses >> 10);
        nanos = passages = nanosMax = octetsFormes = octetsPoses = posesEnvoyees = 0;
        return s;
    }

    /** Les tranches de l'espace forment un seul monde. */
    private static String monde(ServerLevel l) {
        return SpaceSliceLevels.isSlice(l.dimension()) ? "espace" : l.dimension().identifier().toString();
    }

    private static double hauteur(ServerLevel l, double y) {
        OptionalInt t = SpaceSliceLevels.indexOf(l);
        return t.isPresent() ? SpaceSlices.toGlobalY(t.getAsInt(), y) : y;
    }

    private static void tick(MinecraftServer server) {
        tick++;
        ReglagesServeur r = ReglagesServeur.get();
        if (tick % PERIODE != 0) return;
        long debut = System.nanoTime();
        if (r.distanceVaisseaux > 0) recenser(server);
        Map<String, List<ServerPlayer>> parMonde = new HashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) parMonde.computeIfAbsent(monde(p.level()), k -> new ArrayList<>()).add(p);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Observateur o = OBSERVATEURS.get(p.getUUID());
            if (o != null && ServerPlayNetworking.canSend(p, Paquets.Mouvements.TYPE)) servir(p, o, r, parMonde);
        }
        long duree = System.nanoTime() - debut;
        nanos += duree;
        nanosMax = Math.max(nanosMax, duree);
        passages++;
    }

    private static void recenser(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            var navires = ShipManager.get(level).ships();
            if (navires.isEmpty()) continue;
            String monde = monde(level);
            for (ShipEntity v : navires) if (!v.isRemoved()) relever(level, monde, v);
        }
        for (Iterator<Fiche> it = FICHES.values().iterator(); it.hasNext(); ) {
            Fiche f = it.next();
            if (f.vu == tick) continue;
            if (!f.endormi) {
                Entity.RemovalReason raison = f.vaisseau == null ? null : f.vaisseau.getRemovalReason();
                if (raison != null && !raison.shouldDestroy() && raison.shouldSave()) endormir(f);
                else if (tick - f.vu > GRACE_DISPARITION || raison != null && raison.shouldDestroy()) it.remove();
            } else if (tick % 20 == 0 && absent(server, f)) it.remove();
        }
    }

    /** Une fiche endormie dont la zone est chargée depuis 5 s sans que le vaisseau soit là : il n'existe plus. */
    private static boolean absent(MinecraftServer server, Fiche f) {
        for (ServerLevel l : server.getAllLevels()) {
            if (!l.dimension().identifier().toString().equals(f.dimension)) continue;
            long c = ChunkPos.pack(BlockPos.containing(f.x, f.yLocal, f.z));
            f.absenceVerifiee = l.isPositionTickingWithEntitiesLoaded(c) ? f.absenceVerifiee + 1 : 0;
            return f.absenceVerifiee >= 5;
        }
        return true;
    }

    private static void endormir(Fiche f) {
        f.endormi = true;
        f.vaisseau = null;
        f.stockageCode = null;
        f.absenceVerifiee = 0;
        Paquets.Pose p = f.pose;
        f.pose = new Paquets.Pose(p.numero(), p.x(), p.y(), p.z(), p.qx(), p.qy(), p.qz(), p.qw(), p.cx(), p.cy(), p.cz(), 0, 0, 0, 0, 0, 0);
        f.poseChangee = tick;
    }

    private static void relever(ServerLevel level, String monde, ShipEntity v) {
        BoundingBox b = v.getStorage().bounds();
        if (b == null) return;
        Fiche f = FICHES.computeIfAbsent(v.getUUID(), Fiche::new);
        f.vaisseau = v;
        f.endormi = false;
        f.vu = tick;
        f.monde = monde;
        f.dimension = level.dimension().identifier().toString();
        ShipTransform t = v.getTransform();
        Vector3dc pos = t.position(), com = t.centerOfMass(), vit = v.getVelocity(), rot = v.getAngularVelocity();
        Quaterniondc q = t.rotation();
        f.x = pos.x();
        f.z = pos.z();
        f.yLocal = pos.y();
        f.y = hauteur(level, pos.y());
        f.rayon = Math.max(2, 0.5 * Math.sqrt((double) b.getXSpan() * b.getXSpan() + (double) b.getYSpan() * b.getYSpan() + (double) b.getZSpan() * b.getZSpan()));
        boolean fixe = v.isParked() || v.isAsleep() || vit.lengthSquared() + rot.lengthSquared() < 1e-4;
        Paquets.Pose p = new Paquets.Pose(f.numero, f.x, f.y, f.z, (float) q.x(), (float) q.y(), (float) q.z(), (float) q.w(), (float) com.x(), (float) com.y(), (float) com.z(),
            fixe ? 0 : (float) vit.x(), fixe ? 0 : (float) vit.y(), fixe ? 0 : (float) vit.z(), fixe ? 0 : (float) rot.x(), fixe ? 0 : (float) rot.y(), fixe ? 0 : (float) rot.z());
        if (!p.equals(f.pose)) {
            f.pose = p;
            f.poseChangee = tick;
        }
        ShipBlockStorage s = v.getStorage();
        if (!f.codage && codagesEnCours < 2 && tick >= f.prochainCodage && !OBSERVATEURS.isEmpty()
            && (f.octets == null || f.stockageCode != s || f.blocsCodes != s.modificationCount() || f.peintureCodee != Peintures.version(s))) coder(level.getServer(), f, s);
    }

    private static void coder(MinecraftServer server, Fiche f, ShipBlockStorage s) {
        f.codage = true;
        codagesEnCours++;
        f.stockageCode = s;
        f.blocsCodes = s.modificationCount();
        f.peintureCodee = Peintures.version(s);
        Peintures.Lecteur peinture = Peintures.lecteur(s);
        Forme.Photo photo = new Forme.Photo();
        s.forEachBlock((x, y, z, etat) -> {
            // le voile d'un champ de force est transparent : de loin il ferait un mur plein
            if (!ForceFieldBlock.is(etat)) photo.ajouter(x, y, z, Block.getId(etat), peinture.marque(BlockPos.asLong(x, y, z)));
        });
        CompletableFuture.supplyAsync(() -> {
            Forme forme = Forme.de(photo);
            return forme == null ? null : Map.entry(forme, forme.coder());
        }, Util.backgroundExecutor()).whenCompleteAsync((res, err) -> {
            codagesEnCours = Math.max(0, codagesEnCours - 1);
            f.codage = false;
            // un vaisseau en chantier change sans arrêt : au plus une forme toutes les 5 s
            f.prochainCodage = tick + 100;
            if (err != null) Horizon.LOG.warn("Forme du vaisseau {} non calculée", f.id, err);
            if (res == null || res.getValue().length > Paquets.MAX_FORME) return;
            // un voile allumé ou éteint, une cloison intérieure : la coque est la même, rien à renvoyer
            if (f.version > 0 && Arrays.equals(f.octets, res.getValue())) return;
            f.forme = res.getKey();
            f.octets = res.getValue();
            f.version++;
        }, server);
    }

    /** Blocs ajoutés à la portée de suivi : la taille du vaisseau, au-delà d'un petit vaisseau (rien ne change pour eux). */
    public static int margeSuivi(ShipEntity v, ServerPlayer p) {
        double r = v.getBoundingRadius();
        return r <= RAYON_PETIT || !ServerPlayNetworking.canSend(p, Paquets.Mouvements.TYPE) ? 0 : (int) Math.ceil(r - RAYON_PETIT);
    }

    private static int periode(double d) {
        return d < 500 ? 2 : d < 1000 ? 4 : d < 2000 ? 8 : 12;
    }

    private static void servir(ServerPlayer p, Observateur o, ReglagesServeur r, Map<String, List<ServerPlayer>> parMonde) {
        String monde = monde(p.level());
        if (!monde.equals(o.monde)) {
            ServerPlayNetworking.send(p, new Paquets.Retrait(true, new int[0], new int[0]));
            o.monde = monde;
            o.versions.clear();
            o.poses.clear();
            o.visibles.clear();
            o.silhouettes.clear();
        }
        double px = p.getX(), py = hauteur(p.level(), p.getY()), pz = p.getZ();
        double budget = r.kiloOctetsParSeconde * 1024.0;
        o.credit = Math.min(budget * 2, o.credit + budget * PERIODE / 20.0);
        IntArrayList partis = new IntArrayList();
        List<Paquets.Pose> poses = new ArrayList<>();
        int portee = Math.min(r.distanceVaisseaux, o.vaisseaux);
        record Proche(Fiche f, double d) {}
        // prêt bien avant que le vrai vaisseau sorte de la portée du joueur
        double pres = Math.min(96, p.level().getServer().getPlayerList().getViewDistance() * 8);
        List<Proche> proches = new ArrayList<>();
        if (portee > 0) for (Fiche f : FICHES.values()) {
            if (f.octets == null || !monde.equals(f.monde) || f.endormi && !r.vaisseauxEndormis) continue;
            double d = Math.sqrt((f.x - px) * (f.x - px) + (f.y - py) * (f.y - py) + (f.z - pz) * (f.z - pz));
            // tout près, le vrai vaisseau est là : inutile d'envoyer sa forme (marge pour ne pas osciller) ; un géant dont le
            // centre n'est plus chargé peut avoir sa coque tout près : son image prend le relais
            if (d <= portee + (o.visibles.contains(f.numero) ? 32 : 0) && (f.endormi || d - f.rayon > pres || o.visibles.contains(f.numero))) proches.add(new Proche(f, d));
        }
        proches.sort(Comparator.comparingDouble(a -> a.d / a.f.rayon));
        if (proches.size() > r.vaisseauxParJoueur) proches = proches.subList(0, r.vaisseauxParJoueur);
        IntOpenHashSet garde = new IntOpenHashSet();
        for (Proche e : proches) {
            Fiche f = e.f;
            garde.add(f.numero);
            if (o.versions.get(f.numero) != f.version && o.credit > 0) {
                ServerPlayNetworking.send(p, new Paquets.FormeVaisseau(f.numero, f.id, f.octets));
                o.credit -= f.octets.length;
                octetsFormes += f.octets.length;
                if (o.versions.get(f.numero) == 0) o.poses.remove(f.numero);
                o.versions.put(f.numero, f.version);
            }
            if (o.versions.get(f.numero) == 0) continue;
            long envoyee = o.poses.getOrDefault(f.numero, -1L);
            boolean nouvelle = envoyee < 0;
            if (nouvelle || f.poseChangee > envoyee && tick - envoyee >= periode(e.d)) {
                poses.add(f.pose);
                o.poses.put(f.numero, tick);
            }
        }
        o.visibles.addAll(garde);
        for (IntIterator it = o.visibles.iterator(); it.hasNext(); ) {
            int n = it.nextInt();
            if (garde.contains(n)) continue;
            it.remove();
            partis.add(n);
            o.versions.remove(n);
            o.poses.remove(n);
        }
        List<Paquets.Silhouette> silhouettes = new ArrayList<>();
        IntOpenHashSet joueurs = new IntOpenHashSet();
        IntArrayList joueursPartis = new IntArrayList();
        int porteeJ = Math.min(r.distanceJoueurs, o.joueurs);
        if (porteeJ > 0) for (ServerPlayer autre : parMonde.getOrDefault(monde, List.of())) {
            if (autre == p || !montrable(autre, p)) continue;
            double ax = autre.getX(), ay = hauteur(autre.level(), autre.getY()), az = autre.getZ();
            double d = Math.sqrt((ax - px) * (ax - px) + (ay - py) * (ay - py) + (az - pz) * (az - pz));
            if (d > porteeJ || d < 48) continue;
            joueurs.add(autre.getId());
            if (o.silhouettes.contains(autre.getId()) && tick % periode(d) != 0) continue;
            Vec3 v = autre.getKnownMovement().scale(20);
            silhouettes.add(new Paquets.Silhouette(autre.getId(), ax, ay, az, autre.getYRot() % 360F, (float) v.x, (float) v.y, (float) v.z,
                r.pseudos ? autre.getScoreboardName() : ""));
        }
        for (IntIterator it = o.silhouettes.iterator(); it.hasNext(); ) {
            int n = it.nextInt();
            if (!joueurs.contains(n)) {
                it.remove();
                joueursPartis.add(n);
            }
        }
        o.silhouettes.addAll(joueurs);
        if (!partis.isEmpty() || !joueursPartis.isEmpty())
            ServerPlayNetworking.send(p, new Paquets.Retrait(false, partis.toIntArray(), joueursPartis.toIntArray()));
        if (!poses.isEmpty() || !silhouettes.isEmpty()) {
            ServerPlayNetworking.send(p, new Paquets.Mouvements(tick, poses, silhouettes));
            posesEnvoyees += poses.size() + silhouettes.size();
            for (Paquets.Pose q : poses) octetsPoses += q.vx() != 0 || q.vy() != 0 || q.vz() != 0 ? 70 : 46;
            octetsPoses += silhouettes.size() * 42L;
        }
    }

    /** Jamais au loin : mort, spectateur, invisible, accroupi, à bord d'un véhicule ou d'un vaisseau, ou caché par un autre mod. */
    private static boolean montrable(ServerPlayer autre, ServerPlayer pour) {
        return autre.isAlive() && !autre.isSpectator() && !autre.isInvisible() && !autre.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY) && !autre.isCrouching() && !autre.isShiftKeyDown() && !autre.isPassenger()
            && autre.broadcastToPlayer(pour);
    }

    // ---- fiches endormies gardées entre deux démarrages ----

    private static Path fichier(MinecraftServer s) {
        return s.getWorldPath(LevelResource.ROOT).resolve("data").resolve("sc_horizon.dat");
    }

    private static void enregistrer(MinecraftServer server) {
        ListTag liste = new ListTag();
        for (Fiche f : FICHES.values()) {
            if (f.forme == null || f.pose == null || liste.size() >= 1000) continue;
            CompoundTag t = new CompoundTag();
            t.putString("id", f.id.toString());
            t.putString("monde", f.monde);
            t.putString("dimension", f.dimension);
            t.putDouble("y", f.yLocal);
            t.putDouble("rayon", f.rayon);
            Paquets.Pose p = f.pose;
            ListTag pose = new ListTag();
            for (double d : new double[] {p.x(), p.y(), p.z(), p.qx(), p.qy(), p.qz(), p.qw(), p.cx(), p.cy(), p.cz()}) pose.add(net.minecraft.nbt.DoubleTag.valueOf(d));
            t.put("pose", pose);
            // les numéros d'états peuvent changer d'un démarrage à l'autre : la palette est écrite en clair
            ListTag pal = new ListTag();
            for (int e : f.forme.etats()) pal.add(NbtUtils.writeBlockState(Block.stateById(e)));
            t.put("palette", pal);
            t.putByteArray("forme", f.octets);
            liste.add(t);
        }
        CompoundTag racine = new CompoundTag();
        racine.put("vaisseaux", liste);
        try {
            Files.createDirectories(fichier(server).getParent());
            NbtIo.writeCompressed(racine, fichier(server));
        } catch (Exception e) {
            Horizon.LOG.warn("Fiches non enregistrées : {}", e.toString());
        }
    }

    private static void charger(MinecraftServer server) {
        Path f = fichier(server);
        if (!Files.exists(f)) return;
        try {
            ListTag liste = NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()).getListOrEmpty("vaisseaux");
            for (int i = 0; i < liste.size(); i++) {
                CompoundTag t = liste.getCompoundOrEmpty(i);
                UUID id = UUID.fromString(t.getStringOr("id", ""));
                if (FICHES.containsKey(id)) continue;
                Forme lue = Forme.lire(t.getByteArray("forme").orElseThrow());
                ListTag pal = t.getListOrEmpty("palette");
                int[] etats = new int[lue.etats().length];
                for (int k = 0; k < etats.length; k++) etats[k] = Block.getId(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, pal.getCompoundOrEmpty(k)));
                Fiche n = new Fiche(id);
                n.forme = new Forme(lue.minX(), lue.minY(), lue.minZ(), lue.tailleX(), lue.tailleY(), lue.tailleZ(), etats, lue.marques(), lue.cases(), lue.palette());
                n.octets = n.forme.coder();
                n.version = 1;
                n.monde = t.getStringOr("monde", "");
                n.dimension = t.getStringOr("dimension", "");
                n.yLocal = t.getDoubleOr("y", 0);
                n.rayon = t.getDoubleOr("rayon", 8);
                ListTag q = t.getListOrEmpty("pose");
                double[] d = new double[10];
                for (int k = 0; k < 10; k++) d[k] = q.getDoubleOr(k, 0);
                n.x = d[0];
                n.y = d[1];
                n.z = d[2];
                n.pose = new Paquets.Pose(n.numero, d[0], d[1], d[2], (float) d[3], (float) d[4], (float) d[5], (float) d[6], (float) d[7], (float) d[8], (float) d[9], 0, 0, 0, 0, 0, 0);
                n.endormi = true;
                FICHES.put(id, n);
            }
        } catch (Exception e) {
            Horizon.LOG.warn("Fiches enregistrées illisibles, elles se referont : {}", e.toString());
        }
    }
}
