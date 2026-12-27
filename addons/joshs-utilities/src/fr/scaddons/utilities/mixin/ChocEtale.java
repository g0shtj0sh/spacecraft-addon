package fr.scaddons.utilities.mixin;
import com.spacecraft.combat.BlastJobs;
import fr.scaddons.utilities.ChocEnCours;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Réservoir ou réacteur qui explose : les blocs sont frappés sur plusieurs ticks, le même « Job » du début à la fin. */
@Mixin(value = BlastJobs.class, remap = false)
public class ChocEtale {
    @Inject(method = "step", at = @At("HEAD")) private static void ju$debut(ServerLevel l, @Coerce Object job, CallbackInfoReturnable<Integer> r) { ChocEnCours.entrer(job); }
    @Inject(method = "step", at = @At("RETURN")) private static void ju$fin(ServerLevel l, @Coerce Object job, CallbackInfoReturnable<Integer> r) { ChocEnCours.sortir(); }
}
