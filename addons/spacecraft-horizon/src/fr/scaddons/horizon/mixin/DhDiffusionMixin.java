package fr.scaddons.horizon.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.level.AbstractDhServerLevel;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IServerLevelWrapper;
import com.seibel.distanthorizons.core.multiplayer.fullData.FullDataPayload;
import fr.scaddons.horizon.lointain.EnvoiLeger;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Terrain lointain qui vient de changer, diffusé aux joueurs proches : envoyé sans son sous-sol. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.level.AbstractDhServerLevel", remap = false)
public abstract class DhDiffusionMixin {
    @Shadow @Final protected IServerLevelWrapper serverLevelWrapper;

    @WrapOperation(method = "*", at = @At(value = "NEW", target = "(Lcom/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2;Ljava/util/List;)Lcom/seibel/distanthorizons/core/multiplayer/fullData/FullDataPayload;"))
    private FullDataPayload sc_horizon$sansSousSol(FullDataSourceV2 source, List<?> balises, Operation<FullDataPayload> origine) {
        FullDataSourceV2 copie = EnvoiLeger.changement(source, ((AbstractDhServerLevel) (Object) this).getFullDataProvider(), serverLevelWrapper.getWrappedMcObject());
        if (copie == null) return origine.call(source, balises);
        try { return origine.call(copie, balises); } finally { copie.close(); }
    }
}
