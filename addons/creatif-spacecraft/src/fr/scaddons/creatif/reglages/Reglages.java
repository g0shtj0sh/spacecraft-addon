package fr.scaddons.creatif.reglages;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.nbt.LongTag;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.grid.ShipBlockEntityHost;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.mixin.BlueprintDataAccess;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Collection;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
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

    /** Un bloc du plan : numero = 0 si aucune action ne le vise. */
    public record Entree(long pos, int numero, CompoundTag donnees) {
        public BlockPos position() {
            return BlockPos.of(pos);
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

    /** Relit la partie « r » d'un plan ; tout ce qui est faux est ignoré, jamais d'exception. */
    public static @Nullable Reglages lire(@Nullable Tag tag) {
        if (!(tag instanceof CompoundTag t)) return null;
        try {
            if (t.getIntOr("v", 0) != VERSION) return null;
            ListTag l = t.getListOrEmpty("l");
            if (l.isEmpty()) return null;
            if (l.size() > MAX_BLOCS || t.sizeInBytes() > MAX_OCTETS) {
                Creatif.log("plan : réglages trop gros, ignorés (" + l.size() + " blocs)");
                return null;
            }
            Long2ObjectLinkedOpenHashMap<Entree> lus = new Long2ObjectLinkedOpenHashMap<>();
            java.util.Set<Integer> numeros = new java.util.HashSet<>();
            for (Tag x : l) {
                if (!(x instanceof CompoundTag e) || e.getLong("p").isEmpty()) continue;
                long p = e.getLongOr("p", 0L);
                int i = e.getIntOr("i", 0);
                if (lus.containsKey(p) || i < 0 || i > MAX_BLOCS || i != 0 && !numeros.add(i)) continue;
                lus.put(p, new Entree(p, i, e.getCompoundOrEmpty("d")));
            }
            // les cibles une fois tous les numéros connus
            java.util.List<Entree> bons = new java.util.ArrayList<>();
            for (Entree e : lus.values()) {
                CompoundTag d = FiltreReglages.filtrer(e.donnees(), n -> n > 0 && n <= MAX_BLOCS && numeros.contains((int) n) ? n : 0L);
                if (e.numero() != 0 || !d.isEmpty()) bons.add(new Entree(e.pos(), e.numero(), d));
            }
            return bons.isEmpty() ? null : new Reglages(bons);
        } catch (RuntimeException e) {
            Creatif.log("plan : réglages illisibles, ignorés (" + e + ")");
            return null;
        }
    }

    // ---- capture ----

    /** Copie les réglages d'un vaisseau dans le plan qui vient d'en être tiré. Renvoie le nombre d'actions perdues (cible hors du vaisseau), -1 si tout est trop gros pour un plan. */
    public static int capturer(ShipEntity ship, BlueprintData plan) {
        ShipBlockEntityHost host = ship.blockEntityHost();
        BoundingBox box = BlueprintDataAccess.sca$bornes(ship.getStorage());
        if (host == null || box == null) return 0;
        HolderLookup.Provider registres = ship.level().registryAccess();
        Long2ObjectOpenHashMap<SEBlockEntity> parId = new Long2ObjectOpenHashMap<>();
        java.util.List<SEBlockEntity> blocs = new java.util.ArrayList<>();
        for (SEBlockEntity be : host.blockEntities()) {
            BlockPos p = local(be, box);
            if (!concerne(be) || !Plans.stockage(plan).getBlockState(p).is(be.getBlockState().getBlock())) continue;
            blocs.add(be);
            if (be.assignedBlockId() != 0L) parId.putIfAbsent(be.assignedBlockId(), be);
        }
        Long2IntLinkedOpenHashMap numeros = new Long2IntLinkedOpenHashMap(); // position -> numéro
        int[] perdues = {0};
        Long2ObjectLinkedOpenHashMap<CompoundTag> donnees = new Long2ObjectLinkedOpenHashMap<>();
        for (SEBlockEntity be : blocs) {
            CompoundTag brut = new CompoundTag();
            if (be instanceof ProjectorBlockEntity) { // sans relire tout le plan qu'il contient
                brut.putBoolean("enabled", be.isEnabled());
                brut.putString("custom_name", be.customName());
                ListTag g = new ListTag();
                for (String nom : be.groups()) g.add(net.minecraft.nbt.StringTag.valueOf(nom));
                brut.put("groups", g);
            } else {
                brut = be.saveCustomOnly(registres);
            }
            CompoundTag d = FiltreReglages.filtrer(brut, id -> {
                SEBlockEntity vise = parId.get(id);
                if (vise == null) {
                    perdues[0]++;
                    return 0L;
                }
                long p = local(vise, box).asLong();
                int n = numeros.getOrDefault(p, 0);
                if (n == 0) numeros.put(p, n = numeros.size() + 1);
                return n;
            });
            if (!d.isEmpty()) donnees.put(local(be, box).asLong(), d);
        }
        for (long p : numeros.keySet().toLongArray()) donnees.putIfAbsent(p, new CompoundTag());
        java.util.List<Entree> l = new java.util.ArrayList<>();
        for (long p : donnees.keySet().toLongArray()) l.add(new Entree(p, numeros.get(p), donnees.get(p))); // 0 = jamais visé
        // même contrôle que pour un fichier : ce qui sort est toujours relisible
        Reglages r = l.isEmpty() ? null : lire(new Reglages(l).nbt);
        ranger(plan, r);
        if (r == null && !l.isEmpty()) return -1;
        return perdues[0];
    }

    private static BlockPos local(SEBlockEntity be, BoundingBox box) {
        return be.gridPos().offset(-box.minX(), -box.minY(), -box.minZ());
    }
}
