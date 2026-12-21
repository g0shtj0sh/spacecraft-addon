package fr.scaddons.creatif.mixin;

import com.spacecraft.grid.construction.ConveyorComponentSource;
import com.spacecraft.tools.ShipToolBlockEntity;
import fr.scaddons.creatif.Creatif;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Soudeuse de vaisseau créative : composants infinis (comme le joueur en créatif). */
@Mixin(ConveyorComponentSource.class)
public abstract class ConveyorSourceMixin {
    @Shadow @Final private Container buffer;

    private boolean sca$creatif() { return buffer instanceof ShipToolBlockEntity t && Creatif.is(t); }

    @Inject(method = "tryTake", at = @At("HEAD"), cancellable = true)
    private void sca$take(Item item, CallbackInfoReturnable<Boolean> cir) {
        if (sca$creatif()) cir.setReturnValue(true);
    }

    @Inject(method = "infinite", at = @At("HEAD"), cancellable = true)
    private void sca$infinite(CallbackInfoReturnable<Boolean> cir) {
        if (sca$creatif()) cir.setReturnValue(true);
    }
}
