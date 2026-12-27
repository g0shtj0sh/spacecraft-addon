package fr.scaddons.resizer.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionService;
import fr.scaddons.resizer.Pose;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Une pièce de cent blocs ne fait qu'un bruit de pose. */
@Mixin(value = ConstructionService.class, remap = false)
public abstract class BruitMixin {
    @WrapWithCondition(method = "placeFrame", at = @At(value = "INVOKE",
        target = "Lcom/spacecraft/grid/GridContext;playSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;FF)V"))
    private static boolean scresizer$unSeul(GridContext c, BlockPos p, SoundEvent s, float volume, float ton) {
        return !Pose.muet;
    }
}
