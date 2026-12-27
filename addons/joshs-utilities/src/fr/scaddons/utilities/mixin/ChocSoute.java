package fr.scaddons.utilities.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.spacecraft.combat.*;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.utilities.ChocEnCours;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
/** Une réserve de missiles qui saute = un choc de plus, distinct de celui qui l'a fait sauter. */
@Mixin(value = CrashBlasts.class, remap = false)
public class ChocSoute {
    @WrapMethod(method = "explodeNow")
    private static void ju$choc(ServerLevel l, ShipEntity origine, ShipEntity belier, Shooter t, CrashBlasts.Blast b, CrashBlasts.BlastQueue q, Operation<Void> suite) {
        ChocEnCours.entrer(new Object()); try { suite.call(l, origine, belier, t, b, q); } finally { ChocEnCours.sortir(); }
    }
}
