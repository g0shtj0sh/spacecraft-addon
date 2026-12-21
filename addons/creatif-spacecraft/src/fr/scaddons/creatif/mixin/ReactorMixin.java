package fr.scaddons.creatif.mixin;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.power.ReactorBlockEntity;
import fr.scaddons.creatif.Creatif;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Réacteur créatif : 10x sa puissance max, sans uranium, ne brûle rien. */
@Mixin(ReactorBlockEntity.class)
public abstract class ReactorMixin {
    @Shadow private double lastOutput;
    @Shadow private long lastOutputTick;

    private boolean sca$creatif() { return Creatif.is((BlockEntity) (Object) this); }

    @Inject(method = "availableOutput", at = @At("HEAD"), cancellable = true)
    private void sca$available(CallbackInfoReturnable<Double> cir) {
        if (!sca$creatif()) return;
        ReactorBlockEntity self = (ReactorBlockEntity) (Object) this;
        cir.setReturnValue(((SEBlockEntity) self).isWorking() ? self.definition().maxOutputMW() * 10.0 : 0.0);
    }

    @Inject(method = "onOutput", at = @At("HEAD"), cancellable = true)
    private void sca$output(double outputMW, CallbackInfo ci) {
        if (!sca$creatif()) return;
        BlockEntity self = (BlockEntity) (Object) this;
        this.lastOutput = Math.max(0.0, outputMW);
        if (self.getLevel() != null) this.lastOutputTick = self.getLevel().getGameTime();
        ci.cancel();
    }

    @Inject(method = "fuelled", at = @At("HEAD"), cancellable = true)
    private void sca$fuelled(CallbackInfoReturnable<Boolean> cir) {
        if (sca$creatif()) cir.setReturnValue(true);
    }
}
