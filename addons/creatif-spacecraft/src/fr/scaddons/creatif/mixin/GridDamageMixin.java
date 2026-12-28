package fr.scaddons.creatif.mixin;

import com.spacecraft.grid.construction.GridDamage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.collision.ShipImpact;
import fr.scaddons.creatif.baton.Baton;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Un vaisseau porté par le bâton ne s'abîme pas et n'abîme rien. */
@Mixin(value = GridDamage.class, remap = false)
abstract class GridDamageMixin {
    @ModifyVariable(method = "queueImpacts", at = @At("HEAD"), argsOnly = true)
    private static List<ShipImpact> sc_creatif$porte(List<ShipImpact> impacts, ShipEntity ship) {
        return Baton.sansDegats(ship, impacts);
    }
}
