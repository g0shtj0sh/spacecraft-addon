package fr.scaddons.creatif.mixin;

import com.spacecraft.ship.grid.ShipGrid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Relier les réseaux d'un vaisseau qui n'est pas dans le monde (préparation du Dépanneur au démarrage). */
@Mixin(ShipGrid.class)
public interface ShipGridAccess {
	@Invoker("rebuild") void scCreatif$relier();
}
