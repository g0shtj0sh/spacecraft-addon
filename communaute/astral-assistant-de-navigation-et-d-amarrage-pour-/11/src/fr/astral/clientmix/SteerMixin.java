package fr.astral.clientmix;
import fr.astral.Helm;
import com.spacecraft.ship.control.PilotInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=com.spacecraft.client.input.PilotInputCollector.class,remap=false)
abstract class SteerMixin {
    @Inject(method="collect",at=@At("RETURN"),cancellable=true)
    private static void astral$steer(CallbackInfoReturnable<PilotInput> result){
        var input=result.getReturnValue();
        var guided=Helm.guide(input);
        if(input!=guided) result.setReturnValue(guided);
    }
}
