package fr.scaddons.horizon.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Distant Horizons sert la case la plus proche, or les plus proches demandent toujours des chunks complets, bien plus lents :
 * le relief grossier attendait derrière eux. On sert donc une case de chaque sorte à tour de rôle, là où notre générateur sait le
 * faire : le lointain arrive vite, sans laisser de vide autour du joueur.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.generation.queues.WorldGenerationQueue", remap = false)
public abstract class DhFileMixin {
    @Shadow @Final private IDhApiWorldGenerator generator;
    @Unique private boolean sc_horizon$tourGrossier;

    @WrapOperation(method = "tryStartNextWorldGenTask", at = @At(value = "INVOKE",
        target = "Ljava/util/concurrent/ConcurrentHashMap;reduceEntries(JLjava/util/function/Function;Ljava/util/function/BiFunction;)Ljava/lang/Object;"))
    private Object sc_horizon$alterner(ConcurrentHashMap<?, ?> file, long seuil, Function<Object, Object> versCase,
        BiFunction<?, ?, ?> plusProche, Operation<Object> origine) {
        boolean grossier = sc_horizon$tourGrossier = !sc_horizon$tourGrossier;
        if (generator.getLargestDataDetailLevel() > 0) {
            // reduceEntries ignore les entrées rendues nulles.
            Function<Object, Object> deCeTour = e -> {
                long pos = (Long) ((Map.Entry<?, ?>) e).getKey();
                return DhSectionPos.getDetailLevel(pos) > DhSectionPos.SECTION_MINIMUM_DETAIL_LEVEL == grossier ? versCase.apply(e) : null;
            };
            Object trouvee = origine.call(file, seuil, deCeTour, plusProche);
            if (trouvee != null) return trouvee;
        }
        return origine.call(file, seuil, versCase, plusProche);
    }
}
