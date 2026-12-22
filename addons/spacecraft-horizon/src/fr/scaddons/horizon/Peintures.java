package fr.scaddons.horizon;

import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.socle.SocleVaisseau;
import net.fabricmc.loader.api.FabricLoader;

/** Peinture de SpaceCraft Painter, si son Core est là (facultatif : aucune classe du Core n'est chargée sans lui). */
final class Peintures {
    private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("sc_addons_core");

    private Peintures() {}

    interface Lecteur {
        int marque(long pos);
    }

    /** Objet qui change dès que la peinture change. */
    static Object version(ShipBlockStorage s) {
        return PRESENT ? Pont.version(s) : null;
    }

    static Lecteur lecteur(ShipBlockStorage s) {
        return PRESENT ? Pont.lecteur(s) : pos -> 0;
    }

    private static final class Pont {
        static Object version(ShipBlockStorage s) {
            return SocleVaisseau.de(s);
        }

        static Lecteur lecteur(ShipBlockStorage s) {
            return SocleVaisseau.de(s)::get;
        }
    }
}
