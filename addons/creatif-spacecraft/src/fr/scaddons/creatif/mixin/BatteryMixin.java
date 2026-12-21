package fr.scaddons.creatif.mixin;

import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.grid.power.SuppliedPower;
import fr.scaddons.creatif.Creatif;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Batterie créative : toujours pleine, ne se recharge pas, sortie illimitée. */
@Mixin(BatteryBlockEntity.class)
public abstract class BatteryMixin {
    @Shadow private double stored;
    @Shadow @Final private SuppliedPower flow;
    @Shadow public abstract double capacity();

    private boolean sca$creatif() { return Creatif.is((BlockEntity) (Object) this); }

    @Inject(method = "stored", at = @At("HEAD"), cancellable = true)
    private void sca$stored(CallbackInfoReturnable<Double> cir) {
        if (sca$creatif()) cir.setReturnValue(capacity());
    }

    @Inject(method = "maxOutput", at = @At("HEAD"), cancellable = true)
    private void sca$maxOutput(CallbackInfoReturnable<Double> cir) {
        if (sca$creatif() && ((com.spacecraft.content.blockentity.SEBlockEntity) (Object) this).isWorking()) cir.setReturnValue(1.0E9);
    }

    @Inject(method = "maxInput", at = @At("HEAD"), cancellable = true)
    private void sca$maxInput(CallbackInfoReturnable<Double> cir) {
        if (sca$creatif()) cir.setReturnValue(0.0);
    }

    @Inject(method = "onStorageResolved", at = @At("HEAD"), cancellable = true)
    private void sca$resolved(double storedMWh, double flowMW, CallbackInfo ci) {
        if (!sca$creatif()) return;
        BlockEntity self = (BlockEntity) (Object) this;
        this.stored = capacity();
        if (self.getLevel() != null) this.flow.set(flowMW, self.getLevel().getGameTime());
        ci.cancel();
    }
}
