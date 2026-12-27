package fr.scaddons.utilities.mixin;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.*;
import fr.scaddons.utilities.BouclierEntite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
/** Le seul passage de tous les dégâts de blocs : balles, missiles, explosions, chocs. Meuler n'y passe pas. */
@Mixin(value = ConstructionService.class, remap = false)
public class Degats {
    @ModifyVariable(method = "damage(Lcom/spacecraft/grid/GridContext;Lnet/minecraft/core/BlockPos;FLnet/minecraft/util/RandomSource;D)Lcom/spacecraft/grid/construction/ConstructionRules$DamageResult;", at = @At("HEAD"), argsOnly = true)
    private static float ju$bouclier(float points, GridContext c, BlockPos p, float q, RandomSource r, double s) { return BouclierEntite.encaisser(c, p, points); }
}
