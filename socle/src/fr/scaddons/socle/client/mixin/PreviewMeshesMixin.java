package fr.scaddons.socle.client.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.client.preview.PreviewMesh;
import com.spacecraft.client.preview.PreviewMeshes;
import fr.scaddons.socle.client.Apercu;
import java.util.Map;
import java.util.UUID;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SpaceCraft range ses aperçus par id de plan : un plan repeint garde son id, il faut alors oublier l'ancien dessin. */
@Mixin(PreviewMeshes.class)
public abstract class PreviewMeshesMixin {
    @Shadow @Final private static Map<UUID, PreviewMesh> READY;
    @Shadow @Final private static Map<UUID, Object> PENDING;

    @Inject(method = "get", at = @At("HEAD"))
    private static void socle$perime(BlueprintData plan, CallbackInfoReturnable<PreviewMesh> cir) {
        if (!Apercu.perime(plan)) return;
        READY.remove(plan.id());
        PENDING.remove(plan.id()); // un maillage en cours sera jeté à son arrivée (jeton différent)
    }
}
