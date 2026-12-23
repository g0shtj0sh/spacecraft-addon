package fr.scaddons.robotprinter.mixin;

import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.scaddons.robotprinter.Fiche;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute la fiche de la station APRÈS celles de SpaceCraft, par le même chemin et avec les mêmes contrôles. */
@Mixin(value = ConstructionDefinitions.class, remap = false)
public abstract class ConstructionDefinitionsMixin {
    @Shadow
    private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float buildSeconds) {
        throw new AssertionError();
    }

    @Inject(method = "declare", at = @At("TAIL"))
    private static void scrp$station(CallbackInfo ci) {
        ConstructionDefinitions.Builder b = define(Fiche.bloc(), Fiche.CATEGORIE, Fiche.SECONDES).variantOf(Fiche.meneur());
        for (ConstructionDefinition.ComponentGroup g : Fiche.composants()) b.with(g.item(), g.count());
    }
}
