package fr.scaddons.utilities.client.mixin;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.utilities.client.Modules;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** La copie d'une section de vaisseau emporte ce qu'on sait de ses machines : le maillage se fait sur un autre fil. */
@Mixin(targets = "com.spacecraft.client.render.ship.SectionSnapshot", remap = false)
public class Copie implements Modules.Porteur {
    @Unique private Modules.Lieu ju$lieu;
    @Override public Modules.Lieu ju$lieu() { return ju$lieu; }
    @Override public void ju$lieu(Modules.Lieu l) { ju$lieu = l; }
    @Inject(method = "capture", at = @At("RETURN"))
    private static void ju$noter(long cle, ShipBlockStorage blocs, Long2ObjectOpenHashMap<?> copies, CallbackInfoReturnable<?> r) { ((Modules.Porteur) r.getReturnValue()).ju$lieu(Modules.de(blocs)); }
}
