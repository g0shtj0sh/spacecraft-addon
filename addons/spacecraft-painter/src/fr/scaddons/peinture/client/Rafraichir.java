package fr.scaddons.peinture.client;

import com.spacecraft.ship.ShipClientExtension;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.peinture.PaintOps;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.SocleVaisseau;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/** Redessine tout ce qui est peint après un changement de réglage : le sol, l'hologramme du projecteur, puis les vaisseaux (SpaceCraft a son propre maillage). */
final class Rafraichir {
    private Rafraichir() {}

    static void tout() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        mc.levelExtractor.allChanged();
        fr.scaddons.socle.client.Hologramme.redessiner();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ShipEntity ship)) continue;
            Marques m = SocleVaisseau.de(ship.getStorage());
            ShipClientExtension ext = ship.getClientExtension();
            if (ext == null) continue;
            ship.getStorage().forEachBlock((x, y, z, etat) -> { // une vitre peut être peinte sans marque
                if (PaintOps.vitreNous(etat)) ext.onBlockChanged(ship, x, y, z);
            });
            if (m != null) m.forEach((p, v) -> ext.onBlockChanged(ship, BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)));
        }
    }
}
