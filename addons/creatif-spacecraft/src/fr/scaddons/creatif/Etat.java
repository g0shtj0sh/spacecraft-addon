package fr.scaddons.creatif;

import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.content.blockentity.life.GasTankBlockEntity;
import com.spacecraft.content.blockentity.power.ReactorBlockEntity;
import java.util.Locale;
import net.minecraft.world.level.block.entity.BlockEntity;

/** /sccreatif etat x y z : l'état utile d'un bloc (tests). */
final class Etat {
    private Etat() {}

    static String of(BlockEntity be) {
        if (be == null) return "pas d'entité de bloc ici";
        String c = Creatif.is(be) ? "CRÉATIF " : "normal ";
        return c + switch (be) {
            case BatteryBlockEntity b -> String.format(Locale.ROOT, "batterie %.4f/%.4f MWh, flux %.3f MW, sortie max %.1f MW",
                b.stored(), b.capacity(), b.lastFlow(), b.maxOutput());
            case ReactorBlockEntity r -> String.format(Locale.ROOT, "réacteur %s, produit %.3f MW, dispo %.3f MW, uranium %d",
                r.status(), r.output(), r.availableOutput(), r.ingots());
            case GasTankBlockEntity t -> String.format(Locale.ROOT, "réservoir %s %.0f/%.0f L", t.gas(), t.litres(), t.capacity());
            case CargoContainerBlockEntity k -> "conteneur, case 0 : " + k.getItem(0);
            default -> be.getClass().getSimpleName();
        };
    }
}
