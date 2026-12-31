package fr.scaddons.horizon.client.mixin;

import com.seibel.distanthorizons.core.generation.queues.IFullDataSourceRetrievalQueue;
import com.seibel.distanthorizons.core.multiplayer.client.ClientNetworkState;
import fr.scaddons.horizon.client.OrdreLointain;
import java.util.Comparator;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** En multijoueur, l'ordre des demandes envoyées au serveur. La mise à jour des cases déjà connues garde le sien. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.multiplayer.client.AbstractFullDataNetworkRequestQueue", remap = false)
public abstract class DhReseauMixin {
    @Shadow @Final public ClientNetworkState networkState;
    @Unique private boolean sc_horizon$tourGrossier;

    @ModifyArg(method = "sendNextRequest", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;min(Ljava/util/Comparator;)Ljava/util/Optional;"))
    private Comparator<Map.Entry<Long, ?>> sc_horizon$alterner(Comparator<Map.Entry<Long, ?>> origine) {
        if (!((Object) this instanceof IFullDataSourceRetrievalQueue)) return origine;
        sc_horizon$tourGrossier = !sc_horizon$tourGrossier;
        return OrdreLointain.tour(origine, Map.Entry::getKey, sc_horizon$tourGrossier, networkState.sessionConfig.getGeneratorPlan());
    }
}
