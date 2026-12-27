package fr.scaddons.resizer.mixin;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.ship.physics.BlockMass;
import fr.scaddons.resizer.Catalogue;
import fr.scaddons.resizer.EscalierBlock;
import fr.scaddons.resizer.TrancheBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Masse : la part de cube de la tranche, arrondie à 10 kg comme les formes de SpaceCraft. */
@Mixin(value = BlockMass.class, remap = false)
public abstract class MasseMixin {
    @Inject(method = "estimate", at = @At("HEAD"), cancellable = true)
    private static void scresizer$masse(BlockState state, CallbackInfoReturnable<Double> cir) {
        if (state.getBlock() instanceof TrancheBlock t)
            cir.setReturnValue(Math.round((t.materiau == ArmorMaterial.HEAVY ? 330 : 50) * Catalogue.part(t.classe)) * 10.0);
        else if (state.getBlock() instanceof EscalierBlock) cir.setReturnValue(120.0);
    }
}
