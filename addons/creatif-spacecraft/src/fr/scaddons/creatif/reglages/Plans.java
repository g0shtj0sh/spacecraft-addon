package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Anciennes;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import fr.scaddons.creatif.mixin.BlueprintDataAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.jspecify.annotations.Nullable;

/**
 * Les blocs créatifs (violets) et les réglages des blocs suivent un plan de SpaceCraft, sans toucher à son format : une clé À CÔTÉ,
 * « sc_creatif » { m: marques violettes, r: réglages }, que SpaceCraft seul ignore. Les blocs et la peinture sont à SpaceCraft.
 * Un plan enregistré avec Creatif 0.7 rangeait la même chose sous « sc_addons_core » : il est relu tel quel.
 */
public final class Plans {
    private Plans() {}

    public static final String CLE = "sc_creatif";

    public static Marques de(BlueprintData plan) {
        return MarquesVaisseau.de(stockage(plan));
    }

    public static ShipBlockStorage stockage(BlueprintData plan) {
        return ((BlueprintDataAccess) (Object) plan).sca$blocks();
    }

    /** Ce qu'on ajoute au NBT d'un plan, ou null si rien. */
    public static @Nullable CompoundTag versNbt(BlueprintData plan) {
        Marques m = de(plan);
        Reglages r = Reglages.de(plan);
        if (m.isEmpty() && r == null) return null;
        CompoundTag t = new CompoundTag();
        if (!m.isEmpty()) t.put("m", Marques.CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow());
        if (r != null) t.put(Reglages.CLE, r.versNbt());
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
        Reglages.ranger(plan, Reglages.lire(nous.get(Reglages.CLE)));
        ShipBlockStorage s = stockage(plan);
        Marques garde = new Marques();
        lues.forEach((p, v) -> {
            if (!s.getBlockState(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)).isAir()) garde.set(p, 1);
        });
        MarquesVaisseau.poser(s, garde);
    }
}
