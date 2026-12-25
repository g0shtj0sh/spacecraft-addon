package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintSettings;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Anciennes;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import fr.scaddons.creatif.mixin.BlueprintDataAccess;
import net.minecraft.core.BlockPos;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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

    /** Mêmes réglages, mêmes parties mobiles, même signature. */
    public static boolean pareils(BlueprintData a, BlueprintData b) {
        return Reglages.pareils(a, b) && Tetes.pareilles(a, b) && java.util.Objects.equals(Signature.de(a), Signature.de(b));
    }

    /** Ce qu'on ajoute au NBT d'un plan, ou null si rien. */
    public static @Nullable CompoundTag versNbt(BlueprintData plan) throws java.io.IOException {
        Marques m = de(plan);
        Reglages r = Reglages.de(plan);
        Tetes tetes = Tetes.de(plan);
        Signature signature = Signature.de(plan);
        if (m.isEmpty() && r == null && tetes == null && signature == null) return null;
        CompoundTag t = new CompoundTag();
        if (!m.isEmpty()) t.put("m", Marques.CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow());
        if (r != null) t.put(Reglages.CLE, r.versNbt());
        if (tetes != null) t.put(Tetes.CLE, tetes.versNbt());
        if (signature != null) t.put("s", signature.versNbt());
        return t;
    }

    /** Relit notre clé (ou celle de Creatif 0.7) et la range à côté des blocs du plan décodé. */
    public static void relire(CompoundTag racine, BlueprintData plan, BlueprintSettings.Limits limites) {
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
        Tetes tetes = Tetes.lire(nous.get(Tetes.CLE), plan, limites, cles);
        Tetes.ranger(plan, tetes);
        List<BlueprintData> grilles = new ArrayList<>(List.of(plan));
        if (tetes != null) tetes.liste().forEach(t -> grilles.add(t.plan()));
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
