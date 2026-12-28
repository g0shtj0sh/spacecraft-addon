package fr.scaddons.creatif.reglages;

import com.spacecraft.content.block.SEBlock;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.creatif.mixin.BlueprintDataAccess;
import net.minecraft.core.Direction;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.nbt.LongTag;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.grid.ShipBlockEntityHost;
import fr.scaddons.creatif.Creatif;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/**
 * RÉGLAGES DES BLOCS D'UN PLAN (0.8.0) : noms, groupes, barres d'actions, minuteries… que SpaceCraft ne copie pas.
 * - En mémoire : à côté des blocs du plan, comme les marques. Dans le fichier : « sc_creatif.r ».
 * - Un bloc VISÉ par une action porte un petit numéro (1, 2…), et les actions citent ce numéro : l'identifiant réel
 *   du bloc d'origine n'est jamais écrit. À la pose, le numéro devient l'identifiant neuf du bloc posé ({@link PoseReglages}).
 * - Ce qui est gardé : {@link FiltreReglages}. Objet immuable.
 */
public final class Reglages {
    public static final String CLE = "r";
    private static final int VERSION = 1;
    /** Limites d'un fichier venu de n'importe où. */
    static final int MAX_BLOCS = 16384, MAX_OCTETS = 2 << 20;

    /** Un bloc du plan : numero = 0 si aucune action ne le vise. etats et contenus : partie privée (voir {@link FiltreReglages}). */
    public record Entree(long pos, int numero, CompoundTag donnees, CompoundTag etats, CompoundTag contenus) {
        public BlockPos position() {
            return BlockPos.of(pos);
        }

        boolean vide() {
            return numero == 0 && donnees.isEmpty() && etats.isEmpty() && contenus.isEmpty();
        }
    }

    private final Long2ObjectLinkedOpenHashMap<Entree> parPos = new Long2ObjectLinkedOpenHashMap<>();
    private final Int2ObjectOpenHashMap<Entree> parNumero = new Int2ObjectOpenHashMap<>();
    /** Numéro d'un bloc visé -> blocs dont une action ou une condition le cite. Calculé une fois : utile à chaque bloc projeté. */
    private final Int2ObjectOpenHashMap<java.util.Set<Entree>> citants = new Int2ObjectOpenHashMap<>();
    private final CompoundTag nbt;

    private Reglages(Collection<Entree> entrees) {
        ListTag l = new ListTag();
        for (Entree e : entrees) {
            parPos.put(e.pos(), e);
            if (e.numero() != 0) parNumero.put(e.numero(), e);
            citer(e, e.donnees());
            CompoundTag t = new CompoundTag();
            t.putLong("p", e.pos());
            if (e.numero() != 0) t.putInt("i", e.numero());
            t.put("d", e.donnees());
            if (!e.etats().isEmpty()) t.put("x", e.etats());
            if (!e.contenus().isEmpty()) t.put("c", e.contenus());
            l.add(t);
        }
        nbt = new CompoundTag();
        nbt.putInt("v", VERSION);
        nbt.put("l", l);
    }

    public Collection<Entree> entrees() {
        return parPos.values();
    }

    public @Nullable Entree en(long pos) {
        return parPos.get(pos);
    }

    @Nullable Entree numero(int n) {
        return parNumero.get(n);
    }

    Collection<Entree> citants(int n) {
        return citants.getOrDefault(n, java.util.Set.of());
    }

    /** Données déjà filtrées : une cible « bloc » y est toujours { type: "block", id: numéro }. */
    private void citer(Entree e, Tag t) {
        if (t instanceof ListTag l) {
            for (Tag x : l) citer(e, x);
        } else if (t instanceof CompoundTag c) {
            if (c.get("id") instanceof LongTag n && "block".equals(c.getStringOr("type", ""))) {
                citants.computeIfAbsent((int) n.longValue(), k -> new java.util.LinkedHashSet<>()).add(e);
            }
            for (String cle : c.keySet()) citer(e, c.get(cle));
        }
    }

    public CompoundTag versNbt() {
        return nbt.copy();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Reglages r && nbt.equals(r.nbt);
    }

    @Override
    public int hashCode() {
        return nbt.hashCode();
    }

    // ---- rangement dans le plan ----

    public static @Nullable Reglages de(BlueprintData plan) {
        return ((StockageReglages) (Object) Plans.stockage(plan)).sca$reglages();
    }

    public static void ranger(BlueprintData plan, @Nullable Reglages r) {
        ((StockageReglages) (Object) Plans.stockage(plan)).sca$setReglages(r);
    }

    public static boolean pareils(BlueprintData a, BlueprintData b) {
        return Objects.equals(de(a), de(b));
    }

    /** Seuls les blocs de SpaceCraft : leurs réglages sont connus un par un. */
    static boolean concerne(SEBlockEntity be) {
        return "spacecraft".equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).getNamespace());
    }

    // ---- lecture d'un fichier ----

    /** Relit la partie « r » de chaque grille d'un plan (coque puis parties mobiles, numéros communs) ; tout ce qui est faux est ignoré, jamais d'exception. */
    static List<@Nullable Reglages> lire(List<@Nullable Tag> tags) {
        Set<Integer> numeros = new HashSet<>();
        List<List<Entree>> lues = new ArrayList<>();
        long octets = 0;
        for (Tag tag : tags) {
            List<Entree> l = new ArrayList<>();
            try {
                if (tag instanceof CompoundTag t && t.getIntOr("v", 0) == VERSION) {
                    octets += t.sizeInBytes();
                    if (t.getListOrEmpty("l").size() > MAX_BLOCS || octets > MAX_OCTETS) {
                        Creatif.log("plan : réglages trop gros, ignorés");
                        return Collections.nCopies(tags.size(), null);
                    }
                    l = entrees(t.getListOrEmpty("l"), numeros);
                }
            } catch (RuntimeException e) {
                Creatif.log("plan : réglages illisibles, ignorés (" + e + ")");
            }
            lues.add(l);
        }
        // les cibles une fois tous les numéros connus
        LongUnaryOperator ref = n -> n > 0 && n <= MAX_BLOCS && numeros.contains((int) n) ? n : 0L;
        List<@Nullable Reglages> out = new ArrayList<>();
        for (List<Entree> l : lues) {
            List<Entree> bons = new ArrayList<>();
            for (Entree e : l) {
                try {
                    Entree b = new Entree(e.pos(), e.numero(), FiltreReglages.filtrer(e.donnees(), ref), FiltreReglages.etats(e.etats(), ref),
                        FiltreReglages.contenus(e.contenus()));
                    if (!b.vide()) bons.add(b);
                } catch (RuntimeException x) {
                    Creatif.log("plan : réglages d'un bloc illisibles, ignorés (" + x + ")");
                    if (e.numero() != 0) bons.add(new Entree(e.pos(), e.numero(), new CompoundTag(), new CompoundTag(), new CompoundTag()));
                }
            }
            out.add(bons.isEmpty() ? null : new Reglages(bons));
        }
        return out;
    }

    private static List<Entree> entrees(ListTag l, Set<Integer> numeros) {
        Long2ObjectLinkedOpenHashMap<Entree> lus = new Long2ObjectLinkedOpenHashMap<>();
        for (Tag x : l) {
            if (!(x instanceof CompoundTag e) || e.getLong("p").isEmpty()) continue;
            long p = e.getLongOr("p", 0L);
            int i = e.getIntOr("i", 0);
            if (lus.containsKey(p) || i < 0 || i > MAX_BLOCS || i != 0 && !numeros.add(i)) continue;
            lus.put(p, new Entree(p, i, e.getCompoundOrEmpty("d"), e.getCompoundOrEmpty("x"), e.getCompoundOrEmpty("c")));
        }
        return new ArrayList<>(lus.values());
    }

    // ---- capture ----

    /**
     * Une grille du plan en cours de capture : le vaisseau et le plan qui vient d'en être tiré. Case du plan = rot(case du vaisseau) - coin :
     * SpaceCraft écrit une partie mobile dans les axes de la coque. prive : le vaisseau est au joueur.
     */
    record Grille(ShipEntity ship, BlueprintData plan, AxisRotation rot, BlockPos coin, boolean prive) {
        static Grille de(ShipEntity ship, BlueprintData plan, AxisRotation rot, boolean prive) {
            BoundingBox b = BlueprintDataAccess.sca$bornes(ship.getStorage());
            return new Grille(ship, plan, rot, BlockPos.min(rot.apply(b.minX(), b.minY(), b.minZ()), rot.apply(b.maxX(), b.maxY(), b.maxZ())), prive);
        }

        BlockPos dansPlan(BlockPos case_) {
            return rot.apply(case_.getX(), case_.getY(), case_.getZ()).subtract(coin);
        }
    }

    private record Case(int grille, long pos) {}

    /** perdues : actions dont la cible n'est pas dans le plan ; -1 si tout est trop gros. prive : quelque chose d'utile au seul auteur est gardé. */
    record Copie(int perdues, boolean prive) {}

    /** Copie les réglages des grilles d'un vaisseau dans leurs plans. */
    static Copie capturer(List<Grille> grilles, boolean contenus) {
        Long2ObjectOpenHashMap<Case> parId = new Long2ObjectOpenHashMap<>();
        List<List<SEBlockEntity>> blocs = new ArrayList<>();
        for (int g = 0; g < grilles.size(); g++) {
            Grille grille = grilles.get(g);
            List<SEBlockEntity> l = new ArrayList<>();
            ShipBlockEntityHost host = grille.ship().blockEntityHost();
            if (host != null) for (SEBlockEntity be : host.blockEntities()) {
                BlockPos p = grille.dansPlan(be.gridPos());
                if (!concerne(be) || !Plans.stockage(grille.plan()).getBlockState(p).is(be.getBlockState().getBlock())) continue;
                l.add(be);
                if (be.assignedBlockId() != 0L) parId.putIfAbsent(be.assignedBlockId(), new Case(g, p.asLong()));
            }
            blocs.add(l);
        }
        Map<Case, Integer> numeros = new HashMap<>();
        int[] perdues = {0};
        LongUnaryOperator ref = id -> {
            Case vise = parId.get(id);
            if (vise == null) {
                perdues[0]++;
                return 0L;
            }
            return numeros.computeIfAbsent(vise, k -> numeros.size() + 1);
        };
        boolean prive = false;
        List<Map<Long, Entree>> donnees = new ArrayList<>();
        for (int g = 0; g < grilles.size(); g++) {
            Grille grille = grilles.get(g);
            Map<Long, Entree> l = new LinkedHashMap<>();
            for (SEBlockEntity be : blocs.get(g)) {
                CompoundTag brut = tourner(brut(be, contenus && grille.prive()), SEBlock.facing(be.getBlockState()), grille.rot());
                Entree e = new Entree(grille.dansPlan(be.gridPos()).asLong(), 0, FiltreReglages.filtrer(brut, ref),
                    grille.prive() ? FiltreReglages.etats(brut, ref) : new CompoundTag(), contenus ? FiltreReglages.contenus(brut) : new CompoundTag());
                if (e.vide()) continue;
                l.put(e.pos(), e);
                prive |= !e.contenus().isEmpty() || e.etats().contains("persist") || e.etats().contains("autopilot") || e.etats().contains("blueprint");
            }
            donnees.add(l);
        }
        numeros.forEach((c, n) -> donnees.get(c.grille()).merge(c.pos(),
            new Entree(c.pos(), n, new CompoundTag(), new CompoundTag(), new CompoundTag()),
            (la, neuve) -> new Entree(la.pos(), n, la.donnees(), la.etats(), la.contenus())));
        // même contrôle que pour un fichier : ce qui sort est toujours relisible
        List<@Nullable Tag> tags = new ArrayList<>();
        boolean rien = true;
        for (Map<Long, Entree> l : donnees) {
            tags.add(l.isEmpty() ? null : new Reglages(l.values()).nbt);
            rien &= l.isEmpty();
        }
        List<@Nullable Reglages> relus = lire(tags);
        for (int g = 0; g < grilles.size(); g++) ranger(grilles.get(g).plan(), relus.get(g));
        return new Copie(!rien && relus.stream().allMatch(Objects::isNull) ? -1 : perdues[0], prive);
    }

    /** Ce que SpaceCraft enregistre de ce bloc, mis en ordre pour le plan. */
    private static CompoundTag brut(SEBlockEntity be, boolean planDuProjecteur) {
        if (be instanceof ProjectorBlockEntity proj) { // sans réécrire deux fois tout le plan qu'il contient
            CompoundTag t = new CompoundTag();
            t.putBoolean("enabled", be.isEnabled());
            t.putString("custom_name", be.customName());
            ListTag g = new ListTag();
            for (String nom : be.groups()) g.add(net.minecraft.nbt.StringTag.valueOf(nom));
            t.put("groups", g);
            if (planDuProjecteur && proj.plan() != null) {
                try {
                    t.put(ProjectorBlockEntity.BLUEPRINT_KEY, com.spacecraft.blueprint.BlueprintFiles.encode(proj.plan()));
                    t.store(ProjectorBlockEntity.OFFSET_KEY, BlockPos.CODEC, proj.offset());
                    t.putInt(ProjectorBlockEntity.ROTATION_KEY, proj.rotationIndex());
                } catch (java.io.IOException e) {
                    Creatif.log("plan : contenu d'un projecteur non copié (" + e + ")");
                }
            }
            return t;
        }
        CompoundTag t = be.saveCustomOnly(be.getLevel().registryAccess());
        if (t.contains("source") && !t.contains("stopped")) t.putBoolean("stopped", false); // SpaceCraft n'écrit que « arrêté »
        if (t.get("autopilot") instanceof CompoundTag a && "target".equals(a.getStringOr("mode", ""))) { // en attaque : le mode du parcours
            a.putString("mode", a.getStringOr("route_mode", "one_way"));
        }
        return t;
    }

    /** Ce qui suit les axes de la grille et non ceux du bloc : dimensions d'un champ de gravité, projection d'un projecteur. */
    static CompoundTag tourner(CompoundTag d, Direction face, AxisRotation rot) {
        if (rot == AxisRotation.IDENTITY) return d;
        if (d.contains("hx") && d.contains("hy") && d.contains("hz")) {
            BlockPos t = rot.apply(d.getIntOr("hx", 1), d.getIntOr("hy", 1), d.getIntOr("hz", 1));
            d.putInt("hx", Math.abs(t.getX()));
            d.putInt("hy", Math.abs(t.getY()));
            d.putInt("hz", Math.abs(t.getZ()));
        }
        return d.contains(ProjectorBlockEntity.BLUEPRINT_KEY) ? ProjectorBlockEntity.rotated(d, face, rot) : d;
    }
}
