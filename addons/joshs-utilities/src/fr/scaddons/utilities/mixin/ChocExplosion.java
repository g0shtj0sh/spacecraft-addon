package fr.scaddons.utilities.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.spacecraft.combat.ShipExplosions;
import fr.scaddons.utilities.ChocEnCours;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
/** TNT, creeper... : une explosion de Minecraft = un choc. */
@Mixin(value = ShipExplosions.class, remap = false)
public class ChocExplosion {
    @WrapMethod(method = "afterExplosion")
    private static void ju$choc(ServerExplosion e, Operation<Void> suite) { ChocEnCours.entrer(e); try { suite.call(e); } finally { ChocEnCours.sortir(); } }
}
