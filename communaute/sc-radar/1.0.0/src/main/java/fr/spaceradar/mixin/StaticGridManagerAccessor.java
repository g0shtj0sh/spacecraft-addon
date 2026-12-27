package fr.spaceradar.mixin;

import com.spacecraft.grid.staticgrid.StaticGrid;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Les bases chargées d'un monde : SpaceCraft n'en donne pas encore la liste. */
@Mixin(StaticGridManager.class)
public interface StaticGridManagerAccessor {
	@Accessor("grids")
	Set<StaticGrid> spaceradar$grids();
}
