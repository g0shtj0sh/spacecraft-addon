package fr.scaddons.creatif.mixin;

import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.Violet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pose d'un objet créatif : une fois le bloc posé (toutes ses cases créées par SpaceCraft), on pose la marque
 * créative du socle sur chaque case. Le bloc de SpaceCraft lui-même n'est pas changé.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemVioletMixin {
    @Unique private static final ThreadLocal<Boolean> SCA$CREATIF = new ThreadLocal<>();

    @Inject(method = "place", at = @At("HEAD"))
    private void creatif$avant(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        SCA$CREATIF.set(Creatif.is(context.getItemInHand()));
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void creatif$apres(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        boolean creatif = Boolean.TRUE.equals(SCA$CREATIF.get());
        SCA$CREATIF.remove();
        if (!creatif || !cir.getReturnValue().consumesAction() || !(context.getLevel() instanceof ServerLevel level)) return;
        if (Violet.cible(level.getBlockState(context.getClickedPos()))) Violet.marquer(level, context.getClickedPos(), true);
    }
}
