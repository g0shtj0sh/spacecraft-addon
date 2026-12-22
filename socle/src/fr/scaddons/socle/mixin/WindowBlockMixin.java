package fr.scaddons.socle.mixin;

import com.spacecraft.content.block.WindowBlock;
import com.spacecraft.grid.construction.BuildStage;
import fr.scaddons.socle.verre.GlassShapeBlock;
import fr.scaddons.socle.verre.PaintColor;
import fr.scaddons.socle.verre.Verre;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vitre d'origine contre une vitre en forme d'origine : pas de cloison entre les deux (dessin seulement). */
@Mixin(WindowBlock.class)
public abstract class WindowBlockMixin {
    @Inject(method = "skipRendering", at = @At("HEAD"), cancellable = true)
    private void socle$sansCloison(BlockState state, BlockState voisin, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        if (voisin.getBlock() instanceof GlassShapeBlock && !state.hasProperty(PaintColor.PROPERTY) && Verre.couleur(voisin) == PaintColor.NONE
                && BuildStage.isComplete(state) && BuildStage.isComplete(voisin) && Verre.couvre(voisin, state, direction)) cir.setReturnValue(true);
    }
}
