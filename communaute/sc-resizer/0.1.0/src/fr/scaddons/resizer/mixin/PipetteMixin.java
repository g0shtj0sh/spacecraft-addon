package fr.scaddons.resizer.mixin;

import com.spacecraft.content.item.ConstructionToolItem;
import fr.scaddons.resizer.Catalogue;
import fr.scaddons.resizer.TrancheBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pipette sur une tranche : l'outil prend la pente ou le coin réglable, jamais un morceau isolé. SpaceCraft fait de même pour le rideau de hangar. */
@Mixin(value = ConstructionToolItem.class, remap = false)
public abstract class PipetteMixin {
    @Inject(method = "pickedState", at = @At("HEAD"), cancellable = true)
    private static void scresizer$pipette(BlockState state, CallbackInfoReturnable<BlockState> cir) {
        if (state.getBlock() instanceof TrancheBlock) cir.setReturnValue(Catalogue.base(state));
    }
}
