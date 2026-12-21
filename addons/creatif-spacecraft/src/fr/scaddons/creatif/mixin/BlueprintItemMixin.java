package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintItem;
import fr.scaddons.creatif.plans.PlansServeur;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blueprint créatif VIERGE : clic droit = interface (nommer la capture ou ouvrir la bibliothèque) au lieu des commandes. */
@Mixin(BlueprintItem.class)
public abstract class BlueprintItemMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void sca$interfacePlans(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            InteractionResult r = PlansServeur.clicVierge(sp, hand);
            if (r != null) cir.setReturnValue(r);
        }
    }
}
