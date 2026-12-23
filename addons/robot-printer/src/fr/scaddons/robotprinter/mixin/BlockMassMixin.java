package fr.scaddons.robotprinter.mixin;

import com.spacecraft.ship.physics.BlockMass;
import fr.scaddons.robotprinter.Fiche;
import fr.scaddons.robotprinter.RobotPrinterMod;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Masse de la station : celle de sa fiche, pas l'estimation que SpaceCraft fait des blocs des autres mods d'après leur son. */
@Mixin(value = BlockMass.class, remap = false)
public abstract class BlockMassMixin {
    @Inject(method = "estimate", at = @At("HEAD"), cancellable = true)
    private static void scrp$station(BlockState state, CallbackInfoReturnable<Double> cir) {
        if (state.is(Fiche.bloc())) cir.setReturnValue(RobotPrinterMod.MASSE_PAR_CASE_KG);
    }
}
