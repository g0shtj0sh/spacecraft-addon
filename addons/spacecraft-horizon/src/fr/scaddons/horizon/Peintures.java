package fr.scaddons.horizon;

import com.spacecraft.paint.Paint;
import com.spacecraft.ship.storage.ShipBlockStorage;
import net.minecraft.core.BlockPos;

/** Peinture de SpaceCraft (intégrée depuis la 0.3.0), envoyée au même format qu'avant : 17 = couleur libre, puis #RRVVBB. */
final class Peintures {
    private static final int COULEUR_LIBRE = 17;

    private Peintures() {}

    interface Lecteur {
        int marque(long pos);
    }

    /** Nombre qui change dès que la peinture change. */
    static long version(ShipBlockStorage s) {
        return s.paintModificationCount();
    }

    static Lecteur lecteur(ShipBlockStorage s) {
        if (!s.hasPaint()) return pos -> 0;
        return pos -> {
            int p = s.getPaint(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos));
            return Paint.isPainted(p) ? COULEUR_LIBRE | Paint.rgb(p) << 6 : 0;
        };
    }
}
