package fr.scaddons.utilities.mixin;
import com.spacecraft.grid.construction.GridDamage;
import fr.scaddons.utilities.ChocEnCours;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Une collision : l'onde se propage de bloc en bloc, sur un ou plusieurs ticks. */
@Mixin(value = GridDamage.class, remap = false)
public class ChocCollision {
    @Inject(method = "run", at = @At("HEAD")) private static void ju$debut(ServerLevel l, @Coerce Object crash, int budget, CallbackInfoReturnable<Integer> r) { ChocEnCours.entrer(new ChocEnCours.Collision(crash)); }
    @Inject(method = "run", at = @At("RETURN")) private static void ju$fin(ServerLevel l, @Coerce Object crash, int budget, CallbackInfoReturnable<Integer> r) { ChocEnCours.sortir(); }
}
