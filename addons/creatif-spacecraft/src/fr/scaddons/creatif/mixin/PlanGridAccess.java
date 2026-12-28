package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.PlanGrid;
import com.spacecraft.ship.storage.ShipBlockStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Blocs d'une grille de plan : nos données se rangent à côté d'eux. */
@Mixin(PlanGrid.class)
public interface PlanGridAccess {
    @Accessor("blocks")
    ShipBlockStorage sca$blocs();
}
