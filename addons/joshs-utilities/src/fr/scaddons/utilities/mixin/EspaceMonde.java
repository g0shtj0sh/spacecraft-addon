package fr.scaddons.utilities.mixin;
import com.spacecraft.pressure.*;
import com.spacecraft.pressure.world.WorldRoomSpace;
import fr.scaddons.utilities.Champs;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Le champ ferme une FACE de la case (pas la case) : on respire donc jusque dans le plan du champ. */
@Mixin(value = WorldRoomSpace.class, remap = false)
public class EspaceMonde {
    @Shadow @Final private ServerLevel level;
    @Shadow private AirtightProfile profile;
    @Shadow private LeakReason reason;
    @Inject(method = "probe", at = @At("RETURN"))
    private void ju$champ(long pos, CallbackInfoReturnable<Integer> r) {
        Champs c = Champs.duMonde(level);
        if (c == null || r.getReturnValueI() != RoomSpace.CELL) return;
        profile = c.profil(pos, profile);
        if (reason == LeakReason.SKY && c.sousPlafond(pos)) reason = null;
    }
}
