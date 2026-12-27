package fr.scaddons.utilities.client.mixin;
import com.spacecraft.client.render.ship.ShipLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;
@Mixin(value = ShipLayerMesh.class, remap = false)
public interface Maille {
    @Accessor("positions") float[] ju$positions();
    @Accessor("uvs") float[] ju$uvs();
    @Accessor("colors") int[] ju$couleurs();
    @Accessor("lights") int[] ju$lumieres();
    @Accessor("quadShades") byte[] ju$ombres();
    @Invoker("<init>") static ShipLayerMesh ju$neuf(float[] p, float[] u, int[] c, int[] l, byte[] q) { throw new AssertionError(); }
}
