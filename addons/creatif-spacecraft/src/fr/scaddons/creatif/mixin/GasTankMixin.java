package fr.scaddons.creatif.mixin;

import com.spacecraft.content.blockentity.life.GasTankBlockEntity;
import com.spacecraft.grid.gas.GasType;
import fr.scaddons.creatif.Creatif;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Réservoir créatif (H2 ou O2) : toujours plein, puisé en premier, n'absorbe rien. */
@Mixin(GasTankBlockEntity.class)
public abstract class GasTankMixin {
    @Shadow private double litres;
    @Shadow public abstract GasType gas();
    @Shadow public abstract double capacity();

    private boolean sca$creatif() { return Creatif.is((BlockEntity) (Object) this); }

    @Inject(method = "litres", at = @At("HEAD"), cancellable = true)
    private void sca$litres(CallbackInfoReturnable<Double> cir) {
        if (sca$creatif()) cir.setReturnValue(capacity());
    }

    @Inject(method = "gasAmount", at = @At("HEAD"), cancellable = true)
    private void sca$amount(GasType type, CallbackInfoReturnable<Double> cir) {
        if (sca$creatif()) cir.setReturnValue(type == gas() ? capacity() : 0.0);
    }

    @Inject(method = "acceptsGas", at = @At("HEAD"), cancellable = true)
    private void sca$accepts(GasType type, CallbackInfoReturnable<Boolean> cir) {
        if (sca$creatif()) cir.setReturnValue(false);
    }

    @Inject(method = "setGasAmount", at = @At("HEAD"), cancellable = true)
    private void sca$set(GasType type, double amount, CallbackInfo ci) {
        if (!sca$creatif()) return;
        this.litres = capacity();
        ci.cancel();
    }

    /** Ajoutée à la classe (GasNode.extractPriority par défaut = 1) : le créatif est puisé avant les autres. */
    public int extractPriority() {
        return sca$creatif() ? 0 : 1;
    }
}
