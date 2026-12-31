package fr.scaddons.horizon.client.mixin;

import com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataSourceProviderV2;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.scaddons.horizon.client.OrdreLointain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Cases à demander : la file de Distant Horizons est courte, les chunks proches la remplissaient. Voir OrdreLointain. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree", remap = false)
public abstract class DhDemandesMixin {
    @Shadow @Final private FullDataSourceProviderV2 fullDataSourceProvider;

    @Shadow @Final private Set<Long> queuedGenerationPosSet;
    @Unique private final Set<Long> sc_horizon$finies = ConcurrentHashMap.newKeySet();

    @WrapOperation(method = "startQueuedRetrievalTasks", at = @At(value = "INVOKE", target = "Ljava/util/ArrayList;sort(Ljava/util/Comparator;)V"))
    private void sc_horizon$alterner(ArrayList<Long> cases, Comparator<Long> ordre, Operation<Void> origine) {
        OrdreLointain.couvrirLePres(cases, fullDataSourceProvider.getGeneratorPlan(), sc_horizon$finies, queuedGenerationPosSet::contains, pos -> {
            LongArrayList manquantes = fullDataSourceProvider.getPositionsToRetrieve(pos, DhSectionPos.getDetailLevel(pos));
            return manquantes != null && !manquantes.isEmpty();
        });
        origine.call(cases, ordre);
        OrdreLointain.alterner(cases, fullDataSourceProvider.getGeneratorPlan());
    }
}
