package fr.scaddons.utilities.client.mixin;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.ship.light.ShipLightEngine;
import fr.scaddons.utilities.Lumieres;
import fr.scaddons.utilities.client.Modules;
import java.util.function.Predicate;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
/** La lumière intérieure d'un vaisseau compte aussi nos machines allumées. */
@Mixin(value = ShipLightEngine.class, remap = false)
public class LumiereVaisseau {
    @Unique private static final Predicate<BlockState> JU$EMET = s -> s.getLightEmission() > 0 || s.getBlock() instanceof Lumieres.Lumineux;
    @ModifyExpressionValue(method = {"mayHaveEmitters", "compute(Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lcom/spacecraft/ship/light/ShipLightEngine$Sections;)Lcom/spacecraft/ship/light/ShipLightEngine$Field;"},
        at = @At(value = "FIELD", target = "Lcom/spacecraft/ship/light/ShipLightEngine;EMITS:Ljava/util/function/Predicate;"))
    private static Predicate<BlockState> ju$aussi(Predicate<BlockState> p) { return JU$EMET; }
    @ModifyExpressionValue(method = "compute(Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lcom/spacecraft/ship/light/ShipLightEngine$Sections;)Lcom/spacecraft/ship/light/ShipLightEngine$Field;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getLightEmission()I"))
    private static int ju$aspect(int n, @Local(name = "state") BlockState s, @Local(name = "ox") int ox, @Local(name = "oy") int oy, @Local(name = "oz") int oz, @Local(name = "x") int x, @Local(name = "y") int y, @Local(name = "z") int z) {
        return s.getBlock() instanceof Lumieres.Lumineux ? Modules.lumiere(s, ox + x, oy + y, oz + z) : n;
    }
}
