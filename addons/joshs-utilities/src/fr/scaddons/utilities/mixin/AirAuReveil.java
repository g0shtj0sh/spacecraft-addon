package fr.scaddons.utilities.mixin;
import com.spacecraft.ship.ShipEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Vaisseau rechargé : SpaceCraft calcule l'air juste avant de créer les machines du bord. Sans leur commande, le champ de force n'existe pas encore et l'air sauvegardé fuit ; elles sont donc créées juste avant (une seule fois, SpaceCraft le ferait à la ligne suivante). */
@Mixin(value = ShipEntity.class, remap = false)
public class AirAuReveil {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lcom/spacecraft/pressure/ship/ShipRoomManager;tick(J)V"))
    private void ju$machinesAvantAir(CallbackInfo r) { ((ShipEntity) (Object) this).blockEntityHost().ensureLoaded(); }
}
