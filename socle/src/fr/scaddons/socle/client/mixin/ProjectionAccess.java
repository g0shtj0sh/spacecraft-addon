package fr.scaddons.socle.client.mixin;

import com.spacecraft.client.projection.ClientProjections;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Champs d'une projection utiles pour redemander son maillage (Hologramme.redessiner). */
@Mixin(ClientProjections.Projection.class)
public interface ProjectionAccess {
    @Accessor("building")
    boolean sca$enCours();

    @Accessor("meshModels")
    void sca$modeles(BlockStateModelSet models);
}
