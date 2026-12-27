package fr.scaddons.utilities.mixin;
import com.spacecraft.combat.*;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.utilities.BouclierEntite;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Blocs de Minecraft montés sur un vaisseau : ils ont leur propre chemin de dégâts. */
@Mixin(value = VanillaBlockDamage.class, remap = false)
public class DegatsVanilla {
    @ModifyVariable(method = "damageShip(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/ship/ShipEntity;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;FLcom/spacecraft/combat/Shooter;Z)V", at = @At("HEAD"), argsOnly = true)
    private static float ju$arme(float points, ServerLevel l, ShipEntity v, BlockPos p, BlockState s, float q, Shooter t, boolean d) { return points > 0 ? BouclierEntite.encaisser(v, p, points, points) : points; }
    @Inject(method = "crashShip", at = @At("HEAD"), cancellable = true)
    private static void ju$choc(ServerLevel l, ShipEntity v, BlockPos p, BlockState s, double points, boolean cede, RandomSource r, CallbackInfoReturnable<Boolean> c) { if (points > 0 && BouclierEntite.encaisser(v, p, (float) points, (float) points) <= 0) c.setReturnValue(false); }
}
