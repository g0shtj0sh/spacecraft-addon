package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Anciennes;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import com.spacecraft.ship.assembly.LocalMapping;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.creatif.mixin.BlueprintDataAccess;
import fr.scaddons.creatif.mixin.BlueprintPrinterAccess;
import fr.scaddons.creatif.mixin.PlanGridAccess;
import net.minecraft.core.BlockPos;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtOps;
import org.jspecify.annotations.Nullable;

/**
 * Les blocs créatifs (violets) et les réglages des blocs suivent un plan de SpaceCraft, sans toucher à son format : une clé À CÔTÉ,
 * « sc_creatif » { m: marques violettes, r: réglages, b: compléments des parties mobiles, s: sceau }, que SpaceCraft seul ignore. Les blocs et la peinture sont à SpaceCraft.
 * Un plan enregistré avec Creatif 0.7 rangeait la même chose sous « sc_addons_core » : il est relu tel quel.
 */
public final class Plans {
    private Plans() {}

    public static final String CLE = "sc_creatif";

    public static Marques de(BlueprintData plan) {
        return MarquesVaisseau.de(stockage(plan));
    }

    public static ShipBlockStorage stockage(BlueprintData plan) {
        return stockage(plan, 0);
    }

    /** Blocs de la grille « rang » : 0 = la coque, n = la n-ième partie mobile enregistrée par SpaceCraft. */
    public static ShipBlockStorage stockage(BlueprintData plan, int rang) {
        return ((PlanGridAccess) (Object) plan.grid(rang)).sca$blocs();
    }

    /** La grille « rang » vue comme un plan sans partie mobile : mêmes blocs, donc mêmes marques et mêmes réglages. */
    public static BlueprintData vue(BlueprintData plan, int rang) {
        if (plan.parts().isEmpty()) return plan;
        return BlueprintDataAccess.sca$creer(plan.id(), plan.name(), plan.author(), plan.authorName(), plan.created(), plan.anchor(),
            plan.anchorFacing(), plan.grid(rang), List.of(), plan.version());
    }

    /** Toutes les grilles d'un plan, la coque d'abord. */
    static List<BlueprintData> vues(BlueprintData plan) {
        List<BlueprintData> l = new ArrayList<>();
        for (int i = 0; i <= plan.parts().size(); i++) l.add(vue(plan, i));
        return l;
    }

    /** Du plan d'une grille au vaisseau qu'imprime SpaceCraft : R·p - min(R·boîte). */
    static LocalMapping versVaisseau(BlueprintData grille, AxisRotation rot) {
        BoundingBox b = BlueprintPrinterAccess.sca$rotatedBox(grille.bounds(), rot);
        return new LocalMapping(rot, new BlockPos(-b.minX(), -b.minY(), -b.minZ()));
    }

    /** Mêmes réglages, mêmes parties mobiles, même signature. */
    public static boolean pareils(BlueprintData a, BlueprintData b) {
        return Reglages.pareils(a, b) && Bras.pareils(a, b) && Tetes.pareilles(a, b) && java.util.Objects.equals(Signature.de(a), Signature.de(b));
    }

    /** Ce qu'on ajoute au NBT d'un plan, ou null si rien. */
    public static @Nullable CompoundTag versNbt(BlueprintData plan) throws java.io.IOException {
        Marques m = de(plan);
        Reglages r = Reglages.de(plan);
        Tetes tetes = Tetes.de(plan);
        Signature signature = Signature.de(plan);
        ListTag bras = Bras.versNbt(plan);
        if (m.isEmpty() && r == null && tetes == null && bras == null && signature == null) return null;
        CompoundTag t = new CompoundTag();
        if (!m.isEmpty()) t.put("m", Marques.CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow());
        if (r != null) t.put(Reglages.CLE, r.versNbt());
        if (tetes != null) t.put(Tetes.CLE, tetes.versNbt());
        if (bras != null) t.put(Bras.CLE, bras);
        if (signature != null) t.put("s", signature.versNbt());
        return t;
    }

    /** Relit notre clé (ou celle de Creatif 0.7) et la range à côté des blocs du plan décodé. */
    public static void relire(CompoundTag racine, BlueprintData plan) {
        Marques lues;
        CompoundTag nous;
        if (racine.get(CLE) instanceof CompoundTag c) {
            nous = c;
            lues = Anciennes.lire(c.get("m"), 1);
        } else if (racine.get(Anciennes.CORE) instanceof CompoundTag c) {
            nous = c;
            lues = Anciennes.lire(c.get("m"), Anciennes.VIOLET);
        } else {
            return;
        }
        // parties mobiles d'abord : une action peut viser un bloc d'une autre partie
        List<CompoundTag> cles = new ArrayList<>(List.of(nous));
        List<BlueprintData> grilles = new ArrayList<>(List.of(plan));
        if (plan.parts().isEmpty()) { // plan d'avant SpaceCraft 0.4.0 : ses parties mobiles sont chez nous
            Tetes tetes = Tetes.lire(nous.get(Tetes.CLE), plan, cles);
            Tetes.ranger(plan, tetes);
            if (tetes != null) tetes.liste().forEach(t -> grilles.add(t.plan()));
        } else { // elles sont dans le plan de SpaceCraft, qui fait foi
            Bras.lire(nous.get(Bras.CLE), plan, cles, grilles);
        }
        List<Tag> reglages = new ArrayList<>();
        for (int i = 0; i < grilles.size(); i++) reglages.add(cles.get(i).get(Reglages.CLE));
        List<Reglages> relus = Reglages.lire(reglages);
        for (int i = 0; i < grilles.size(); i++) {
            Reglages.ranger(grilles.get(i), relus.get(i));
            violet(grilles.get(i), i == 0 ? lues : Anciennes.lire(cles.get(i).get("m"), 1));
        }
        Signature.ranger(plan, Signature.lire(nous.get("s")));
    }

    private static void violet(BlueprintData plan, Marques lues) {
        ShipBlockStorage s = stockage(plan);
        Marques garde = new Marques();
        lues.forEach((p, v) -> {
            if (!s.getBlockState(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)).isAir()) garde.set(p, 1);
        });
        MarquesVaisseau.poser(s, garde);
    }
}
