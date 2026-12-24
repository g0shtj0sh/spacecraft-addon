package fr.spaceshield.client.mixin;

import com.spacecraft.client.render.ship.ShipLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Les faces d'un vaisseau, lues directement : quatre sommets par face, sans passer par un appel par sommet. */
@Mixin(ShipLayerMesh.class)
public interface ShipLayerMeshAccessor {
	@Accessor("positions")
	float[] spaceshield$positions();

	@Accessor("uvs")
	float[] spaceshield$uvs();

	@Accessor("colors")
	int[] spaceshield$colors();

	@Accessor("lights")
	int[] spaceshield$lights();

	@Accessor("quadShades")
	byte[] spaceshield$shades();
}
