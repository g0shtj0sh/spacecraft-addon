package fr.scaddons.horizon.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import com.spacecraft.space.SpaceDimensions;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sous Y 60, Distant Horizons prend un vide sombre entre deux blocs pour une grotte et le remplit : deux astéroïdes l'un
 * au-dessus de l'autre étaient reliés par un pilier. L'End en est dispensé, l'espace doit l'être aussi.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.transformers.FullDataToRenderDataTransformer", remap = false)
public abstract class DhGrottesMixin {
    @ModifyExpressionValue(method = "setRenderColumnView", at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IDimensionTypeWrapper;isTheEnd()Z"))
    private static boolean sc_horizon$pasDeGrotte(boolean end, @Local(argsOnly = true) IClientLevelWrapper niveau) {
        return end || niveau.getWrappedMcObject() instanceof Level monde && SpaceDimensions.isSpace(monde);
    }
}
