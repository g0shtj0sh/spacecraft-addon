package fr.scaddons.creatif.client.mixin;

import com.spacecraft.client.preview.PreviewMesh;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lit un maillage d'aperçu fait par SpaceCraft, et en crée un plus léger que son moteur dessine comme les siens. */
@Mixin(value = PreviewMesh.class, remap = false)
public interface PreviewMeshAccess {
    @Accessor("positions")
    float[] sca$positions();

    @Accessor("uvs")
    float[] sca$uvs();

    @Accessor("normals")
    float[] sca$normales();

    @Accessor("colors")
    int[] sca$teintes();

    @Accessor("translucentStart")
    int sca$opaques();

    @Invoker("<init>")
    static PreviewMesh sca$creer(float[] positions, float[] uvs, int[] teintes, float[] normales, int opaques, BoundingBox boite, boolean tropDetaille) {
        throw new AssertionError();
    }
}
