package fr.scaddons.socle.mixin;

import com.spacecraft.content.item.ConstructionToolItem;
import fr.scaddons.socle.construction.Fiches;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Copier un bloc au Construction Tool : une vitre peinte donne la vitre de SpaceCraft (la peinture se fait au pistolet). */
@Mixin(value = ConstructionToolItem.class, remap = false)
public abstract class ConstructionToolItemMixin {
    @Inject(method = "pickedState", at = @At("HEAD"), cancellable = true)
    private static void sca$pioche(BlockState state, CallbackInfoReturnable<BlockState> cir) {
        Fiches.Fiche f = Fiches.de(state.getBlock());
        if (f != null && f.pioche() != null) cir.setReturnValue(f.pioche().defaultBlockState());
    }
}
