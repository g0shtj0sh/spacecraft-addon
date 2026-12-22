package fr.scaddons.socle.mixin;

import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.scaddons.socle.construction.Fiches;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute les fiches de construction de nos blocs APRÈS celles de SpaceCraft, par le même chemin et avec les mêmes contrôles. */
@Mixin(value = ConstructionDefinitions.class, remap = false)
public abstract class ConstructionDefinitionsMixin {
    @Shadow
    private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float buildSeconds) {
        throw new AssertionError();
    }

    @Inject(method = "declare", at = @At("TAIL"))
    private static void sca$nosFiches(CallbackInfo ci) {
        for (Fiches.Fiche f : Fiches.lire()) {
            ConstructionDefinitions.Builder b = define(f.bloc(), f.categorie(), f.secondes()).variantOf(f.meneur());
            for (ConstructionDefinition.ComponentGroup g : f.composants()) b.with(g.item(), g.count());
            // « legacy » = coût et soudure connus, absent de la palette
            if (f.canal() == null) b.legacy();
        }
    }
}
