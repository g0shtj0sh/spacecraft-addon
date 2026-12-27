package fr.scaddons.utilities.client.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.spacecraft.client.render.ship.ShipMesh;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.utilities.Lumieres;
import fr.scaddons.utilities.client.Modules;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
/** Le calcul de lumière d'un vaisseau sait de quel vaisseau il s'agit, et une de nos machines qui change le relance. */
@Mixin(value = ShipMesh.class, remap = false)
public class LumiereSuivi {
    @WrapMethod(method = "updateLight") private boolean ju$lieu(ShipBlockStorage blocs, boolean ici, Operation<Boolean> suite) { boolean[] r = {false}; Modules.dans(Modules.de(blocs), () -> r[0] = suite.call(blocs, ici)); return r[0]; }
    @WrapOperation(method = "candidatesAffectLight", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getLightEmission()I"))
    private int ju$nous(BlockState s, Operation<Integer> suite) { return s.getBlock() instanceof Lumieres.Lumineux ? 1 : suite.call(s); }
}
