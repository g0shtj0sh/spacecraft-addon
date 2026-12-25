package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintSettings;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lecture contrôlée d'un plan déjà décompressé (celle de SpaceCraft pour un fichier) : parties mobiles, plan d'un projecteur. */
@Mixin(BlueprintFiles.class)
public interface BlueprintFilesAccess {
    @Invoker("decode")
    static BlueprintFiles.Read sca$decode(CompoundTag tag, BlueprintSettings.Limits limits) throws BlueprintFiles.PlanFileException {
        throw new AssertionError();
    }
}
