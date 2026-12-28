package fr.spaceaddition.client.mixin;

import com.spacecraft.client.render.ship.ShipLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Les faces d'un vaisseau, lues directement : quatre sommets par face, sans passer par un appel par sommet. */
@Mixin(ShipLayerMesh.class)
public interface ShipLayerMeshAccessor {
	@Accessor("positions")
	float[] spaceaddition$positions();

	@Accessor("uvs")
	float[] spaceaddition$uvs();

	@Accessor("colors")
	int[] spaceaddition$colors();

	@Accessor("lights")
	int[] spaceaddition$lights();

	@Accessor("quadShades")
	byte[] spaceaddition$shades();
}
