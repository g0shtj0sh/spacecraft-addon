package fr.scaddons.utilities.client.mixin;
import fr.scaddons.utilities.client.MicroEnMain;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Le micro de la Sono dans la main d'un joueur vu de l'extérieur. */
@Mixin(ArmedEntityRenderState.class)
public class MainAutres {
    @Inject(method = "extractArmedEntityRenderState", at = @At("TAIL"))
    private static void ju$micro(LivingEntity e, ArmedEntityRenderState s, ItemModelResolver r, float p, CallbackInfo i) {
        InteractionHand m = MicroEnMain.main(e); if (m == null) return; boolean droite = (m == InteractionHand.MAIN_HAND) == (e.getMainArm() == HumanoidArm.RIGHT); ItemStack o = MicroEnMain.image();
        if (droite) { s.rightHandItemStack = o; r.updateForLiving(s.rightHandItemState, o, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, e); } else { s.leftHandItemStack = o; r.updateForLiving(s.leftHandItemState, o, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, e); }
    }
}
