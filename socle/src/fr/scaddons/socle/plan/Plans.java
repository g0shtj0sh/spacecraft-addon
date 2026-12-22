package fr.scaddons.socle.plan;

import com.mojang.serialization.Dynamic;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.socle.Canal;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.Migration;
import fr.scaddons.socle.Socle;
import fr.scaddons.socle.SocleVaisseau;
import fr.scaddons.socle.mixin.BlueprintDataAccess;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * PLANS (0.2.0) : les marques (peinture, violet) suivent un plan de SpaceCraft, sans toucher à son format.
 * - En mémoire : les marques sont dans le stockage du plan (même champ à nous que pour un vaisseau).
 * - Dans un fichier de plan (.nbt), un transfert ou un projecteur : une clé À CÔTÉ, « sc_addons_core »
 *   { m: marques, b: [ { p: position, s: bloc d'origine } ], r: réglages des blocs } ; SpaceCraft seul l'ignore.
 * - Nos BLOCS (vitres peintes, vitres en forme…) n'existent pas sans nos addons : dans le fichier, ils sont écrits
 *   sous la forme d'un bloc de SpaceCraft équivalent (substitut déclaré par l'addon) et le bloc d'origine est gardé
 *   dans « b ». Avec l'addon : le bloc d'origine revient. Sans : le plan reste lisible (le substitut).
 */
public final class Plans {
    private Plans() {}

    public static final String CLE = "sc_addons_core";

    /** Un addon déclare un substitut de SpaceCraft pour ses blocs (null = pas le sien). */
    public interface Substitut {
        @Nullable BlockState substitut(BlockState notreBloc);
    }

    private static final List<Substitut> SUBSTITUTS = new CopyOnWriteArrayList<>();

    public static void ajouterSubstitut(Substitut s) {
        SUBSTITUTS.add(s);
    }

    /** Pour un substitut : reprend sur « vers » les propriétés de même nom et de même valeur possible. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static BlockState copierEtats(BlockState de, BlockState vers) {
        for (net.minecraft.world.level.block.state.properties.Property p : de.getProperties()) {
            for (net.minecraft.world.level.block.state.properties.Property q : vers.getProperties()) {
                if (q.getName().equals(p.getName()) && q.getPossibleValues().contains(de.getValue(p))) {
                    vers = (BlockState) vers.setValue(q, (Comparable) de.getValue(p));
                }
            }
        }
        return vers;
    }

    static @Nullable BlockState substitut(BlockState s) {
        for (Substitut f : SUBSTITUTS) {
            BlockState r = f.substitut(s);
            if (r != null) return r;
        }
        return null;
    }

    public static Marques de(BlueprintData plan) {
        return SocleVaisseau.de(((BlueprintDataAccess) (Object) plan).sca$blocks());
    }

    public static ShipBlockStorage stockage(BlueprintData plan) {
        return ((BlueprintDataAccess) (Object) plan).sca$blocks();
    }

    /** Marques d'un plan copiées sur la position d'arrivée ; le violet seulement si la pose est créative. */
    public static int pourPose(int marques, boolean creatif) {
        return creatif ? marques : Canal.CREATIF.ecrire(marques, 0);
    }

    // ---- fichier ----

    /** Ce qu'on ajoute au NBT d'un plan, ou null si rien. Les blocs « à nous » ont déjà été remplacés (voir encode). */
    public static @Nullable CompoundTag versNbt(Marques m, @Nullable ListTag originaux, @Nullable Reglages reglages) {
        boolean marques = m != null && !m.isEmpty();
        boolean blocs = originaux != null && !originaux.isEmpty();
        if (!marques && !blocs && reglages == null) return null;
        CompoundTag t = new CompoundTag();
        if (marques) t.put("m", Marques.CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow());
        if (blocs) t.put("b", originaux);
        if (reglages != null) t.put(Reglages.CLE, reglages.versNbt());
        return t;
    }

    /** Lecture de la clé « sc_addons_core » + reprise des vieux plans (anciennes propriétés dans les états). */
    public record Lu(Marques marques, @Nullable ListTag originaux, @Nullable Reglages reglages) {}

    public static @Nullable Lu lire(CompoundTag racine) {
        Marques anciennes = Migration.vaisseau(racine.get("blocks"));
        Marques m = null;
        ListTag b = null;
        Reglages r = null;
        if (racine.get(CLE) instanceof CompoundTag t) {
            Tag tm = t.get("m");
            if (tm != null) m = Marques.CODEC.parse(NbtOps.INSTANCE, tm).resultOrPartial(e -> Socle.log("plan : marques illisibles (" + e + ")")).orElse(null);
            b = t.getListOrEmpty("b");
            r = Reglages.lire(t.get(Reglages.CLE));
        }
        Marques tout = Marques.fusion(anciennes, m);
        if ((tout == null || tout.isEmpty()) && (b == null || b.isEmpty()) && r == null) return null;
        return new Lu(tout == null ? Marques.VIDE : tout, b, r);
    }

    /** Remet nos blocs (si l'addon est là) puis les marques, dans le stockage d'un plan décodé. */
    public static void appliquer(BlueprintData plan, Lu lu) {
        ShipBlockStorage s = stockage(plan);
        Reglages.ranger(plan, lu.reglages());
        int remis = 0, absents = 0;
        if (lu.originaux() != null) {
            for (Tag t : lu.originaux()) {
                if (!(t instanceof CompoundTag e)) continue;
                long p = e.getLongOr("p", Long.MIN_VALUE);
                if (p == Long.MIN_VALUE || e.get("s") == null) continue;
                BlockState st = BlockState.CODEC.parse(new Dynamic<>(NbtOps.INSTANCE, e.get("s"))).result().orElse(null);
                if (st == null || st.isAir() || !BuiltInRegistries.BLOCK.containsKey(BuiltInRegistries.BLOCK.getKey(st.getBlock()))) {
                    absents++;
                    continue;
                }
                // seulement si la case porte toujours le substitut (plan non modifié par ailleurs)
                BlockState la = s.getBlockState(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
                if (la.isAir()) continue;
                s.setBlockState(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), st);
                remis++;
            }
        }
        // les marques après les blocs (un bloc remplacé par un autre perd ses marques)
        Marques m = lu.marques();
        if (m != null && !m.isEmpty()) {
            Marques garde = new Marques();
            m.forEach((p, v) -> {
                if (!s.getBlockState(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)).isAir()) garde.set(p, v);
            });
            SocleVaisseau.poser(s, Marques.fusion(SocleVaisseau.de(s), garde));
        }
        if (absents > 0) Socle.log("plan « " + plan.name() + " » : " + absents + " bloc(s) d'un addon absent, gardé(s) en bloc SpaceCraft");
    }

    /**
     * Encodage : si le plan contient nos blocs, on encode une COPIE où ils sont remplacés par leur substitut,
     * et on garde les blocs d'origine dans « b ». Renvoie null si le plan n'a aucun bloc à nous.
     */
    public static @Nullable Copie copieSansNosBlocs(BlueprintData plan) {
        if (SUBSTITUTS.isEmpty()) return null;
        ShipBlockStorage src = stockage(plan);
        ListTag originaux = new ListTag();
        ShipBlockStorage[] copie = new ShipBlockStorage[1];
        src.forEachBlock((x, y, z, state) -> {
            BlockState sub = substitut(state);
            if (sub == null) return;
            if (copie[0] == null) copie[0] = dupliquer(src);
            copie[0].setBlockState(x, y, z, sub);
            CompoundTag e = new CompoundTag();
            e.putLong("p", BlockPos.asLong(x, y, z));
            e.put("s", BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow());
            originaux.add(e);
        });
        if (copie[0] == null) return null;
        return new Copie(copie[0], originaux);
    }

    public record Copie(ShipBlockStorage stockage, ListTag originaux) {}

    private static ShipBlockStorage dupliquer(ShipBlockStorage src) {
        ShipBlockStorage d = new ShipBlockStorage();
        src.forEachBlock(d::setBlockState);
        return d;
    }
}
