package fr.scaddons.socle.mixin;

import com.spacecraft.ship.physics.BlockMass;
import fr.scaddons.socle.construction.Fiches;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Masse des blocs de nos addons : celle de leur fiche. SpaceCraft estime les blocs des autres mods d'après leur son (verre : 300 kg, sa vitre : 400). */
@Mixin(value = BlockMass.class, remap = false)
public abstract class BlockMassMixin {
    @Inject(method = "estimate", at = @At("HEAD"), cancellable = true)
    private static void sca$fiche(BlockState state, CallbackInfoReturnable<Double> cir) {
        Fiches.Fiche f = Fiches.de(state.getBlock());
        if (f != null) cir.setReturnValue(f.masseKg());
    }
}
