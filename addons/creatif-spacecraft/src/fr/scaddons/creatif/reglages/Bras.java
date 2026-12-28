package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPart;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.jspecify.annotations.Nullable;

/**
 * Depuis SpaceCraft 0.4.0, un plan garde lui-même ce que portent rotors, charnières et pistons (blocs, peinture, angle). Creatif
 * n'enregistre plus ces blocs : seulement ce qui manque, sous « sc_creatif.b », une entrée par partie et dans leur ordre
 * { r: réglages, m: violet, n: nom, i: axe lié à l'envers, a: angle au-delà d'un tour }.
 */
public record Bras(String nom, boolean inverse, double angle) {
    static final String CLE = "b";
    /** angle : NaN quand celui de SpaceCraft suffit. */
    static final Bras RIEN = new Bras("", false, Double.NaN);

    public Bras {
        nom = com.spacecraft.gps.GpsNames.sanitize(nom);
    }

    static Bras de(BlueprintData vue) {
        Bras b = ((StockageReglages) (Object) Plans.stockage(vue)).sca$bras();
        return b == null ? RIEN : b;
    }

    static void ranger(BlueprintData vue, Bras b) {
        ((StockageReglages) (Object) Plans.stockage(vue)).sca$setBras(b.equals(RIEN) ? null : b);
    }

    /** Un rotor à butées peut dépasser un demi-tour, que SpaceCraft ramène dans un tour. */
    double valeur(BlueprintPart p) {
        return Double.isFinite(angle) && Math.abs(angle) < 1.0e5 && Math.abs(Math.IEEEremainder(angle - p.value(), 2.0 * Math.PI)) < 1.0e-6 ? angle : p.value();
    }

    CompoundTag versNbt() {
        CompoundTag t = new CompoundTag();
        if (!nom.isEmpty()) t.putString("n", nom);
        if (inverse) t.putBoolean("i", true);
        if (Double.isFinite(angle)) t.putDouble("a", angle);
        return t;
    }

    static boolean pareils(BlueprintData a, BlueprintData b) {
        if (a.parts().size() != b.parts().size()) return false;
        for (int i = 1; i <= a.parts().size(); i++) {
            BlueprintData x = Plans.vue(a, i), y = Plans.vue(b, i);
            if (!Reglages.pareils(x, y) || !de(x).equals(de(y))) return false;
        }
        return true;
    }

    /** Une entrée par partie, ou null s'il n'y a rien à ajouter à ce qu'écrit SpaceCraft. */
    static @Nullable ListTag versNbt(BlueprintData plan) {
        ListTag l = new ListTag();
        boolean rien = true;
        for (int i = 1; i <= plan.parts().size(); i++) {
            BlueprintData vue = Plans.vue(plan, i);
            CompoundTag t = de(vue).versNbt();
            Marques m = MarquesVaisseau.de(Plans.stockage(vue));
            Reglages r = Reglages.de(vue);
            if (!m.isEmpty()) t.put("m", Marques.CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow());
            if (r != null) t.put(Reglages.CLE, r.versNbt());
            rien &= t.isEmpty();
            l.add(t);
        }
        return rien ? null : l;
    }

    /**
     * Ajoute à « cles » et « grilles » chaque partie et notre clé, pour que réglages et violet se relisent avec ceux de la coque. SpaceCraft
     * retire une partie incohérente et renumérote les suivantes : si le compte n'y est plus, rien n'est remis sur les parties.
     */
    static void lire(@Nullable Tag tag, BlueprintData plan, List<CompoundTag> cles, List<BlueprintData> grilles) {
        if (!(tag instanceof ListTag l) || l.size() != plan.parts().size()) return;
        for (int i = 0; i < l.size(); i++) {
            CompoundTag t = l.get(i) instanceof CompoundTag c ? c : new CompoundTag();
            BlueprintData vue = Plans.vue(plan, i + 1);
            ranger(vue, new Bras(t.getStringOr("n", ""), t.getBooleanOr("i", false), t.getDoubleOr("a", Double.NaN)));
            cles.add(t);
            grilles.add(vue);
        }
    }
}
