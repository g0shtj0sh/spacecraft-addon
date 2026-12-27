package fr.scaddons.utilities.mixin;
import com.spacecraft.pressure.*;
import com.spacecraft.pressure.ship.ShipRoomSpace;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.utilities.Champs;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value = ShipRoomSpace.class, remap = false)
public class EspaceVaisseau {
    @Shadow @Final private ShipBlockStorage storage;
    @Shadow private AirtightProfile profile;
    @Shadow private boolean exposed;
    @Inject(method = "probe", at = @At("RETURN"))
    private void ju$champ(long pos, CallbackInfoReturnable<Integer> r) {
        Champs c = Champs.duVaisseau(storage);
        if (c != null && !exposed) profile = c.profil(pos, profile);
    }
}
