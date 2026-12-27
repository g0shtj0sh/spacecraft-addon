package fr.scaddons.resizer.client.mixin;

import com.spacecraft.client.render.armor.ArmorShapeOutlines;
import fr.scaddons.resizer.client.Rendu;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Contour de visée : les arêtes exactes de la tranche, pas les marches de sa hitbox. */
@Mixin(value = ArmorShapeOutlines.class, remap = false)
public abstract class ContourMixin {
    @Inject(method = "edges(Lnet/minecraft/world/level/block/state/BlockState;)[F", at = @At("RETURN"), cancellable = true)
    private static void scresizer$aretes(BlockState s, CallbackInfoReturnable<float[]> cir) {
        if (cir.getReturnValue() == null) cir.setReturnValue(Rendu.contour(s));
    }
}
